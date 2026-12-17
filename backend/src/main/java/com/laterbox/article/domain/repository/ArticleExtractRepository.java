package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.FallbackType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 본문 수집 결과를 글에 반영하는 SQL. 세 메서드 모두 결과 반영 트랜잭션 안에서 불린다(PRD 4.3).
 * 스스로는 트랜잭션을 열지 않아 부르는 쪽(JobResultService.complete)의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleExtractRepository {

    private final JdbcClient jdbcClient;

    /**
     * 제목·작성자·대체 요약 종류를 저장하고 수집 완료·요약 대기로 바꾼다.
     * 삭제된 글은 건드리지 않으며, 바꾼 건수를 돌려준다.
     */
    public int markExtracted(Long articleId, String title, String author, FallbackType fallbackType, Instant now) {
        return jdbcClient.sql("""
                        UPDATE articles SET title = :title, author = :author, fallback_type = :fallbackType,
                                            extract_status = 'COMPLETED', summary_status = 'PENDING', updated_at = :now
                         WHERE id = :id AND deleted_at IS NULL
                        """)
                .param("title", title)
                .param("author", author)
                .param("fallbackType", fallbackType.name())
                .param("now", Timestamp.from(now))
                .param("id", articleId)
                .update();
    }

    /** 정제한 본문과 대체 요약을 저장한다. 글 하나에 한 행이라 이미 있으면 예외로 전체를 되돌린다. */
    public void insertContent(Long articleId, String contentHtml, boolean contentTruncated, String fallbackSummary) {
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary, content_source)
                        VALUES (:articleId, :contentHtml, :contentTruncated, :fallbackSummary, 'AUTO')
                        """)
                .param("articleId", articleId)
                .param("contentHtml", contentHtml)
                .param("contentTruncated", contentTruncated)
                .param("fallbackSummary", fallbackSummary)
                .update();
    }

    /**
     * AI 요약 작업을 바로 가져갈 수 있게 넣는다(PRD 4.1(2)). 같은 글에 살아 있는 요약 작업이 이미 있으면
     * 유니크 인덱스(ux_jobs_article_type_active) 위반 예외가 나 전체가 되돌아간다(정상 흐름에서는 없는 상황이라 조용히 넘기지 않는다).
     */
    public void insertSummarizeJob(Long articleId, Instant now) {
        jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'SUMMARIZE', 'PENDING', 'AUTO', 0, :now, :now, :now)
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }
}
