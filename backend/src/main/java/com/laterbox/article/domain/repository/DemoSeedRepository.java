package com.laterbox.article.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 데모 예시 글을 넣는 SQL(PRD 2장, Task 075). 상태를 정해진 값 그대로 넣으며, 작업 큐(jobs)에는 넣지 않아
 * 실제 수집·요약이 일어나지 않는다. DemoArticleSeedService의 트랜잭션 안에서 불린다.
 */
@Repository
@RequiredArgsConstructor
public class DemoSeedRepository {

    private final JdbcClient jdbcClient;

    /**
     * 예시 글을 넣고 ID를 돌려준다. 같은 사용자의 삭제되지 않은 글에 같은 주소가 있으면 넣지 않고 빈 값이다.
     * 그래서 서버를 다시 켜도 같은 글이 두 번 들어가지 않는다(부분 유니크 인덱스 ux_articles_user_url_active).
     */
    public Optional<Long> insertArticleIfAbsent(Long userId, String originalUrl, String normalizedUrl, String source,
                                                String title, String author, String extractStatus,
                                                String summaryStatus, String fallbackType, boolean read,
                                                Instant savedAt) {
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, title, author,
                                              extract_status, summary_status, fallback_type, is_read,
                                              created_at, updated_at)
                        VALUES (:userId, :originalUrl, :normalizedUrl, :source, :title, :author,
                                :extractStatus, :summaryStatus, :fallbackType, :read, :savedAt, :savedAt)
                        ON CONFLICT (user_id, normalized_url) WHERE deleted_at IS NULL DO NOTHING
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("originalUrl", originalUrl)
                .param("normalizedUrl", normalizedUrl)
                .param("source", source)
                .param("title", title, Types.VARCHAR)
                .param("author", author, Types.VARCHAR)
                .param("extractStatus", extractStatus)
                .param("summaryStatus", summaryStatus)
                .param("fallbackType", fallbackType)
                .param("read", read)
                .param("savedAt", Timestamp.from(savedAt))
                .query(Long.class)
                .optional();
    }

    /** 정제한 본문과 대체 요약을 넣는다. 출처는 자동 수집(AUTO)으로 둔다. */
    public void insertContent(Long articleId, String contentHtml, boolean contentTruncated, String fallbackSummary) {
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary,
                                                      content_source)
                        VALUES (:articleId, :contentHtml, :contentTruncated, :fallbackSummary, 'AUTO')
                        """)
                .param("articleId", articleId)
                .param("contentHtml", contentHtml)
                .param("contentTruncated", contentTruncated)
                .param("fallbackSummary", fallbackSummary, Types.VARCHAR)
                .update();
    }

    /**
     * AI 요약 3~5문장을 넣는다. 모델이 만든 것이 아니므로 모델·토큰 수·처리 시간은 비워 둔다(NULL).
     */
    public void insertSummary(Long articleId, List<String> lines, Instant createdAt) {
        // 넷째·다섯째 문장은 없을 수 있어 NULL로 저장한다
        String line4 = null;
        String line5 = null;
        if (lines.size() > 3) {
            line4 = lines.get(3);
        }
        if (lines.size() > 4) {
            line5 = lines.get(4);
        }
        jdbcClient.sql("""
                        INSERT INTO article_summaries (article_id, line1, line2, line3, line4, line5, is_partial,
                                                       created_at)
                        VALUES (:articleId, :line1, :line2, :line3, :line4, :line5, false, :createdAt)
                        """)
                .param("articleId", articleId)
                .param("line1", lines.get(0))
                .param("line2", lines.get(1))
                .param("line3", lines.get(2))
                .param("line4", line4, Types.VARCHAR)
                .param("line5", line5, Types.VARCHAR)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }
}
