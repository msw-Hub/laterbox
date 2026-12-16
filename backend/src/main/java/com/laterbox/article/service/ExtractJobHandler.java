package com.laterbox.article.service;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.repository.ArticleExtractRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.rule.ContentSanitizer;
import com.laterbox.article.domain.rule.FallbackSummaryPicker;
import com.laterbox.article.domain.rule.PageMetadataExtractor;
import com.laterbox.infra.http.FetchException;
import com.laterbox.infra.http.FetchResult;
import com.laterbox.infra.http.SafeHttpClient;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.JobFailedException;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.ResultWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.nodes.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * 본문 수집(EXTRACT) 작업 처리기(PRD FR-03, Task 055). 글의 원래 주소를 SafeHttpClient로 받아 제목·작성자를 뽑는다.
 * 이 클래스에는 트랜잭션을 걸지 않는다. 외부 요청이 도는 동안 DB 트랜잭션이 열려 있으면 안 되기 때문이다(PRD 4.3).
 * 같은 파싱 결과(Document)로 본문을 정제한다(Task 056). 대체 요약을 고르고 본문 저장·요약 작업 생성을 결과 반영 트랜잭션에 넘긴다(Task 057).
 * 강제 종료 확인용 처리기(DiagnosticExtractHandler)를 켜면 이 처리기는 등록되지 않는다(종류마다 처리기 하나).
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "laterbox.worker.diagnostic-handler.enabled", havingValue = "false", matchIfMissing = true)
@EnableConfigurationProperties(ContentProperties.class)
@RequiredArgsConstructor
public class ExtractJobHandler implements JobHandler {

    private static final String ARTICLE_GONE = "CANCELLED_BY_DELETE"; // PRD 4.6: 글이 삭제돼 작업을 취소한다

    private final ArticleRepository articleRepository;
    private final ArticleExtractRepository articleExtractRepository;
    private final SafeHttpClient safeHttpClient;
    private final Clock clock;
    private final ContentProperties contentProperties;

    @Override
    public JobType jobType() {
        return JobType.EXTRACT;
    }

    @Override
    public ResultWriter handle(ClaimedJob job) {
        // 1. 글의 원래 주소를 읽는다(짧은 조회). 글이 없거나 삭제됐으면 처리하지 않는다
        Optional<Article> article = articleRepository.findById(job.articleId());
        if (article.isEmpty() || article.get().getDeletedAt() != null) {
            throw new JobFailedException(ARTICLE_GONE, "글이 삭제되어 수집하지 않는다");
        }

        // 2. 외부 요청은 SafeHttpClient만 거친다. 실패 이유 이름이 PRD 4.6 오류 유형과 같아 그대로 넘긴다
        FetchResult fetched;
        try {
            fetched = safeHttpClient.fetch(article.get().getOriginalUrl());
        } catch (FetchException e) {
            throw new JobFailedException(e.getError().name(), "본문 수집 실패: " + e.getError().name(),
                    e.getRetryAfter());
        }

        // 3. 바이트를 파싱한다. 파싱 자체가 실패하면 PARSE_FAILED
        Document document;
        try {
            document = PageMetadataExtractor.parse(fetched);
        } catch (IOException | RuntimeException e) {
            // 본문·예외 메시지는 남기지 않고 예외 종류만 남긴다(SEC-08)
            log.warn("HTML 파싱 실패: jobId={}, reason={}", job.id(), e.getClass().getSimpleName());
            throw new JobFailedException("PARSE_FAILED", "HTML 파싱 실패");
        }

        // 4. 제목·작성자를 고른다. 출처는 저장 때 넣은 호스트를 그대로 둔다
        String title = PageMetadataExtractor.title(document);
        String author = PageMetadataExtractor.author(document);

        // 5. 본문을 정제한다(트랜잭션 밖). 정제 후 보이는 글자가 없으면 EMPTY_CONTENT(PRD 4.6)
        ContentSanitizer.Result content = ContentSanitizer.sanitize(document, contentProperties.maxSanitizedLength());
        // 본문을 고른 방법을 남긴다(Task 110 측정용). 상한 초과는 예상 가능한 실패(warn), 그 밖의 예외는 예외 상황(error)
        if (content.method() == ContentSanitizer.PickMethod.FALLBACK_LIMIT) {
            log.warn("본문 고르기 되돌림: jobId={}, method={}, reason={}", job.id(), content.method(), content.reason());
        } else if (content.method() == ContentSanitizer.PickMethod.FALLBACK_ERROR) {
            log.error("본문 고르기 되돌림: jobId={}, method={}, reason={}", job.id(), content.method(), content.reason());
        } else {
            log.info("본문 고르기: jobId={}, method={}", job.id(), content.method());
        }
        if (content.empty()) {
            throw new JobFailedException("EMPTY_CONTENT", "정제한 본문이 비어 있다");
        }

        // 6. 대체 요약을 고른다(트랜잭션 밖). 저장 단계는 계산 없이 값만 넣는다
        FallbackSummaryPicker.Result fallback = FallbackSummaryPicker.pick(document, content.html());

        // 7. 저장은 결과 반영 트랜잭션에서 한다(번호표·삭제 확인을 통과한 뒤에만 불린다).
        //    글 갱신, 본문 저장, 요약 작업 생성이 한 트랜잭션이라 하나라도 실패하면 모두 되돌아가고,
        //    EXTRACT 작업의 완료 처리도 같은 트랜잭션이다(PRD 4.1(2·3), 4.3)
        return new ResultWriter() {
            @Override
            public void write(Long articleId) {
                Instant now = clock.instant();
                int updated = articleExtractRepository.markExtracted(articleId, title, author, fallback.type(), now);
                if (updated == 0) {
                    throw new IllegalStateException("수집 결과를 반영할 글이 없다: articleId=" + articleId);
                }
                articleExtractRepository.insertContent(articleId, content.html(), content.truncated(),
                        fallback.summary());
                articleExtractRepository.insertSummarizeJob(articleId, now);
            }
        };
    }
}
