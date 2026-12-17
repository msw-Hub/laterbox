package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/**
 * 본문 직접 넣기(PRD FR-18, 4.1(5))의 SQL. 모두 ArticleManualContentWriter의 트랜잭션 안에서 불린다.
 * 값을 바꾸는 문장은 JdbcClient만 쓴다(같은 트랜잭션에서 JPA가 옛값을 들고 있지 않게).
 */
@Repository
@RequiredArgsConstructor
public class ArticleManualContentRepository {

    private final JdbcClient jdbcClient;

    /** 잠근 글의 상태 두 가지. */
    public record LockedArticle(ExtractStatus extractStatus, SummaryStatus summaryStatus) {
    }

    /**
     * 글 행을 잠그고 상태를 읽는다. 조건에 사용자 ID를 넣어 남의 글·삭제한 글·없는 글은 모두 빈 값이다(SEC-07).
     * 작업 가져오기(글과 작업을 함께 SKIP LOCKED)와 서로 기다리지 않는다.
     */
    public Optional<LockedArticle> lockOwned(Long articleId, Long userId) {
        return jdbcClient.sql("""
                        SELECT extract_status, summary_status
                          FROM articles
                         WHERE id = :articleId AND user_id = :userId AND deleted_at IS NULL
                           FOR UPDATE
                        """)
                .param("articleId", articleId)
                .param("userId", userId)
                .query((rs, rowNum) -> new LockedArticle(ExtractStatus.valueOf(rs.getString("extract_status")),
                        SummaryStatus.valueOf(rs.getString("summary_status"))))
                .optional();
    }

    /** 본문을 넣는다. 이미 있으면 같은 행을 덮어쓰고 출처를 MANUAL로 한다. */
    public void upsertManualContent(Long articleId, String contentHtml, boolean contentTruncated,
                                    String fallbackSummary) {
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary,
                                                      content_source)
                        VALUES (:articleId, :contentHtml, :contentTruncated, :fallbackSummary, 'MANUAL')
                        ON CONFLICT (article_id) DO UPDATE
                           SET content_html = EXCLUDED.content_html, content_truncated = EXCLUDED.content_truncated,
                               fallback_summary = EXCLUDED.fallback_summary, content_source = 'MANUAL'
                        """)
                .param("articleId", articleId)
                .param("contentHtml", contentHtml)
                .param("contentTruncated", contentTruncated)
                .param("fallbackSummary", fallbackSummary)
                .update();
    }

    /** 제목(없으면 지금 제목 유지)·대체 요약 종류를 바꾸고 수집 완료·요약 대기로 만든다. 바꾼 건수를 돌려준다. */
    public int markManualContent(Long articleId, String title, FallbackType fallbackType, Instant now) {
        return jdbcClient.sql("""
                        UPDATE articles SET title = COALESCE(:title, title), fallback_type = :fallbackType,
                                            extract_status = 'COMPLETED', summary_status = 'PENDING', updated_at = :now
                         WHERE id = :articleId AND deleted_at IS NULL
                        """)
                .param("title", title)
                .param("fallbackType", fallbackType.name())
                .param("now", Timestamp.from(now))
                .param("articleId", articleId)
                .update();
    }

    /**
     * 살아 있는 요약 작업(대기·실행 중)이 없을 때만 새로 넣는다. 한 문장이라 동시에 불려도 하나만 생긴다
     * (부분 유니크 인덱스 ux_jobs_article_type_active). 만들었으면 1, 이미 있어 건너뛰었으면 0이다.
     * 이미 있는 대기 작업(재시도 대기 포함)은 고치지 않는다: 요약은 실행할 때 본문을 읽는다(docs/API.md 22번).
     */
    public int insertSummarizeJobIfAbsent(Long articleId, Instant now) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'SUMMARIZE', 'PENDING', 'AUTO', 0, :now, :now, :now)
                        ON CONFLICT (article_id, job_type) WHERE status IN ('PENDING', 'PROCESSING') DO NOTHING
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }
}
