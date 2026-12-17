package com.laterbox.article.service;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.entity.ArticleContent;
import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.domain.repository.ArticleContentRepository;
import com.laterbox.article.domain.repository.ArticleManualContentRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.repository.ArticleSaveRepository;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.article.domain.rule.FallbackSummaryPicker;
import com.laterbox.article.domain.rule.ManualContentBuilder;
import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.global.config.DailySaveLimitProperties;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.DailyLimitExceededException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * 본문 직접 넣기의 저장(PRD FR-18, 4.1(5), Task 111). 글 행 잠금부터 요약 작업 생성까지 한 트랜잭션이다.
 * 외부 요청은 없다. 어느 단계든 실패하면 한도 차감까지 함께 되돌아간다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleManualContentWriter {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul"); // 하루 한도의 날짜 기준

    private final ArticleManualContentRepository manualContentRepository;
    private final ArticleSaveRepository articleSaveRepository;
    private final ArticleRepository articleRepository;
    private final ArticleContentRepository articleContentRepository;
    private final ArticleSummaryRepository articleSummaryRepository;
    private final DailySaveLimitProperties dailySaveLimitProperties;
    private final Clock clock;

    /**
     * 본문을 저장하고 바뀐 글을 돌려준다. title이 null이면 제목을 바꾸지 않는다.
     */
    @Transactional
    public ArticleDetailResponse write(LoginUser loginUser, Long articleId, String title,
                                       ManualContentBuilder.Built built) {
        Instant now = clock.instant();

        // 1. 데모는 한도가 없어 넣을 수 없다(보안 설정이 먼저 막지만 한 겹 더 둔다)
        Integer limit = dailySaveLimitProperties.limitOf(loginUser.role());
        if (limit == null) {
            throw new BusinessException(ErrorCode.DEMO_READ_ONLY, "한도가 없는 역할의 본문 넣기 시도");
        }

        // 2. 글 행을 먼저 잠근다. 0건이면 남의 글·삭제한 글·없는 글이고 모두 같은 404다(SEC-07)
        ArticleManualContentRepository.LockedArticle locked = manualContentRepository
                .lockOwned(articleId, loginUser.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "본문 넣기 대상 없음"));

        // 3. 수집 대기·수집 중이거나 AI가 요약하는 중이면 막는다. 요약 대기는 허용한다
        if (locked.extractStatus() == ExtractStatus.PENDING || locked.extractStatus() == ExtractStatus.PROCESSING
                || locked.summaryStatus() == SummaryStatus.PROCESSING) {
            log.warn("본문 넣기 거절(작업 중): articleId={}, extract={}, summary={}", articleId,
                    locked.extractStatus(), locked.summaryStatus());
            throw new BusinessException(ErrorCode.ARTICLE_CONTENT_LOCKED, "수집 또는 요약 작업 중인 글");
        }

        // 4. 이미 본문이 있는 글(수집 완료)이면 하루 한도를 1개 쓴다. 수집 실패 글은 쓰지 않는다
        boolean charged = false;
        if (locked.extractStatus() == ExtractStatus.COMPLETED) {
            LocalDate today = LocalDate.ofInstant(now, SEOUL);
            if (articleSaveRepository.increaseDailyCount(loginUser.userId(), today, limit) == 0) {
                log.warn("하루 저장 한도 초과(본문 다시 넣기): userId={}, limit={}", loginUser.userId(), limit);
                throw new DailyLimitExceededException(limit, "본문 다시 넣기의 하루 한도 초과");
            }
            charged = true;
        }

        // 5. 대체 요약을 본문 발췌로 다시 만들고 본문을 넣는다(있으면 같은 행을 덮어쓴다)
        FallbackSummaryPicker.Result fallback = FallbackSummaryPicker.pickExcerpt(built.html());
        manualContentRepository.upsertManualContent(articleId, built.html(), built.truncated(), fallback.summary());

        // 6. 옛 본문으로 만든 AI 요약·태그를 지운다(FR-18). 같은 트랜잭션이라 뒤 단계가 실패하면 되살아난다
        articleSummaryRepository.deleteTags(articleId);
        articleSummaryRepository.deleteSummary(articleId);

        // 7. 글 상태를 수집 완료·요약 대기로 바꾼다. 0건이면 잠근 글이 사라진 것이라 예외로 되돌린다
        int updated = manualContentRepository.markManualContent(articleId, title, fallback.type(), now);
        if (updated == 0) {
            throw new IllegalStateException("본문을 반영할 글이 없다: articleId=" + articleId);
        }

        // 8. 살아 있는 요약 작업이 없을 때만 새로 만든다. 있으면 그대로 두어 실행 때 새 본문을 읽게 한다(재시도 횟수도 그대로)
        int createdJobs = manualContentRepository.insertSummarizeJobIfAbsent(articleId, now);
        log.info("본문 직접 넣기: userId={}, articleId={}, source={}, truncated={}, charged={}, summaryJobCreated={}",
                loginUser.userId(), articleId, sourceOf(built), built.truncated(), charged, createdJobs == 1);

        // 9. 바뀐 글을 읽어 돌려준다. 위 변경은 JdbcClient로만 했으므로 JPA가 옛값을 들고 있지 않다
        Article article = articleRepository.findById(articleId)
                .orElseThrow(() -> new IllegalStateException("방금 바꾼 글을 읽지 못함: articleId=" + articleId));
        ArticleContent content = articleContentRepository.findById(articleId)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 본문을 읽지 못함: articleId=" + articleId));
        // 요약을 지웠고 상태가 요약 대기라 AI 요약과 태그는 비어 있다
        return ArticleDetailResponse.from(article, content, null, List.of());
    }

    // 로그용: 붙여넣은 서식을 썼는지
    private String sourceOf(ManualContentBuilder.Built built) {
        if (built.usedHtml()) {
            return "HTML";
        }
        return "TEXT";
    }
}
