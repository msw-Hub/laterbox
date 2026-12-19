package com.laterbox.article.service;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.entity.ArticleContent;
import com.laterbox.article.domain.repository.ArticleContentRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.infra.ollama.ChatResult;
import com.laterbox.infra.ollama.OllamaClient;
import com.laterbox.infra.ollama.OllamaException;
import com.laterbox.infra.ollama.OllamaProperties;
import com.laterbox.infra.ollama.SummaryAnswer;
import com.laterbox.infra.ollama.SummaryPrompt;
import com.laterbox.infra.ollama.SummarySchema;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.JobFailedException;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.ResultWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * AI 요약(SUMMARIZE) 작업 처리기(PRD FR-05, 4.1(4), 6.3, Task 067). 저장한 본문을 모델에 보내 요약 3~5문장과 키워드를 받는다.
 * 이 클래스에는 트랜잭션을 걸지 않는다. AI 호출이 도는 동안 DB 트랜잭션이 열려 있으면 안 되기 때문이다(PRD 4.3).
 * 모델의 답은 글자로 저장만 하고 어떤 동작에도 쓰지 않는다(5.4).
 */
@Component
@RequiredArgsConstructor
public class SummarizeJobHandler implements JobHandler {

    private static final String ARTICLE_GONE = "CANCELLED_BY_DELETE"; // PRD 4.6: 글이 삭제돼 작업을 취소한다

    private final ArticleRepository articleRepository;
    private final ArticleContentRepository articleContentRepository;
    private final ArticleSummaryRepository articleSummaryRepository;
    private final OllamaClient ollamaClient;
    private final OllamaProperties ollamaProperties;
    private final Clock clock;

    @Override
    public JobType jobType() {
        return JobType.SUMMARIZE;
    }

    @Override
    public ResultWriter handle(ClaimedJob job) {
        // 1. 글이 살아 있는지 읽는다(짧은 조회). 없거나 삭제됐으면 AI를 부르지 않는다
        Optional<Article> article = articleRepository.findById(job.articleId());
        if (article.isEmpty() || article.get().getDeletedAt() != null) {
            throw new JobFailedException(ARTICLE_GONE, "글이 삭제되어 요약하지 않는다");
        }

        // 2. 본문을 읽는다. 요약 작업이 있는데 본문이 없는 것은 예상 못한 상태라 점유 만료 복구에 맡긴다
        Optional<ArticleContent> content = articleContentRepository.findById(job.articleId());
        if (content.isEmpty()) {
            throw new IllegalStateException("요약할 본문이 없다: articleId=" + job.articleId());
        }

        // 3. 본문 앞부분으로 요청을 만든다
        SummaryPrompt prompt = SummaryPrompt.of(content.get().getContentHtml(), ollamaProperties.maxInputChars());

        // 4. 트랜잭션 밖에서 AI를 부르고 답을 검사한다. 실패 이유 이름이 PRD 4.6 오류 유형과 같아 그대로 넘긴다.
        //    메시지는 last_error에 남으므로 원인 예외나 응답 내용을 담지 않고 고정 문구만 쓴다(SEC-08)
        ChatResult result;
        SummaryAnswer answer;
        try {
            result = ollamaClient.chat(prompt.messages(), SummarySchema.SCHEMA);
            answer = SummaryAnswer.parse(result);
        } catch (OllamaException e) {
            throw new JobFailedException(e.getError().name(), "AI 요약 실패: " + e.getError().name());
        }

        // 5. 저장은 결과 반영 트랜잭션에서 한다(번호표·삭제 확인을 통과한 뒤에만 불린다).
        //    요약, 태그, 글 상태, 작업 완료가 한 트랜잭션이라 하나라도 실패하면 모두 되돌아간다(PRD 4.3)
        return new ResultWriter() {
            @Override
            public void write(Long articleId) {
                Instant now = clock.instant();
                articleSummaryRepository.upsertSummary(articleId, answer.lines(), prompt.partial(),
                        ollamaProperties.model(), result.promptEvalCount(), result.evalCount(),
                        result.elapsed().toMillis(), now);
                // 다시 요약하면 태그 수가 줄 수 있어 지우고 다시 넣는다
                articleSummaryRepository.deleteTags(articleId);
                int position = 1;
                for (String keyword : answer.keywords()) {
                    articleSummaryRepository.insertTag(articleId, position, keyword);
                    position++;
                }
                if (articleSummaryRepository.markSummarized(articleId, now) == 0) {
                    throw new IllegalStateException("요약 결과를 반영할 글이 없다: articleId=" + articleId);
                }
            }
        };
    }
}
