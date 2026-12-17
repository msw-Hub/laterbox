package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 글 저장·하루 카운터·수집 작업을 SQL로 다룬다(PRD 6.2). 동시 요청에서도 중복과 한도가 지켜지도록
 * 판단을 조회 뒤 코드가 아니라 DB 한 문장(ON CONFLICT, 조건부 UPDATE)에 맡긴다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleSaveRepository {

    // has_summary: 요약 행이 있어야 summaryType이 AI다(Task 067)
    private static final String SUMMARY_COLUMNS =
            "id, title, original_url, source, created_at, is_read, extract_status, summary_status, fallback_type, "
                    + "EXISTS (SELECT 1 FROM article_summaries s WHERE s.article_id = articles.id) AS has_summary";

    private final JdbcClient jdbcClient;

    /**
     * 새 글을 넣는다. 같은 사용자의 삭제되지 않은 글에 같은 주소가 있으면 넣지 않고 빈 값이다.
     * 같은 주소가 동시에 들어오면 뒤 요청은 앞 트랜잭션이 끝날 때까지 기다린 뒤 판단한다(부분 유니크 인덱스).
     */
    public Optional<ArticleSummaryResponse> insertIfAbsent(Long userId, String originalUrl, String normalizedUrl,
                                                           String source, Instant now) {
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :originalUrl, :normalizedUrl, :source, 'PENDING', 'WAITING', 'NONE', false,
                                :now, :now)
                        ON CONFLICT (user_id, normalized_url) WHERE deleted_at IS NULL DO NOTHING
                        RETURNING\s""" + SUMMARY_COLUMNS)
                .param("userId", userId)
                .param("originalUrl", originalUrl)
                .param("normalizedUrl", normalizedUrl)
                .param("source", source)
                .param("now", Timestamp.from(now))
                .query(ArticleSaveRepository::toSummary)
                .optional();
    }

    /** 그 사용자의 삭제되지 않은 같은 주소 글을 찾는다. */
    public Optional<ArticleSummaryResponse> findActive(Long userId, String normalizedUrl) {
        return jdbcClient.sql("SELECT " + SUMMARY_COLUMNS + """
                         FROM articles
                        WHERE user_id = :userId AND normalized_url = :normalizedUrl AND deleted_at IS NULL
                        """)
                .param("userId", userId)
                .param("normalizedUrl", normalizedUrl)
                .query(ArticleSaveRepository::toSummary)
                .optional();
    }

    /**
     * 그날 카운터를 하나 올린다. 한도에 닿았으면 올리지 않고 0을 돌려준다.
     * 행이 없을 때 두 요청이 동시에 만들어도 하나만 생기도록 먼저 0으로 만들어 둔 뒤 조건부로 올린다.
     */
    public int increaseDailyCount(Long userId, LocalDate day, int limit) {
        jdbcClient.sql("""
                        INSERT INTO daily_save_counts (user_id, day, count) VALUES (:userId, :day, 0)
                        ON CONFLICT (user_id, day) DO NOTHING
                        """)
                .param("userId", userId)
                .param("day", day)
                .update();
        return jdbcClient.sql("""
                        UPDATE daily_save_counts SET count = count + 1
                         WHERE user_id = :userId AND day = :day AND count < :limit
                        """)
                .param("userId", userId)
                .param("day", day)
                .param("limit", limit)
                .update();
    }

    /** 새 글의 본문 수집 작업을 바로 가져갈 수 있게 넣는다(PRD 4.1(1)). */
    public void insertExtractJob(Long articleId, Instant now) {
        jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'EXTRACT', 'PENDING', 'AUTO', 0, :now, :now, :now)
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static ArticleSummaryResponse toSummary(ResultSet rs, int rowNum) throws SQLException {
        return ArticleSummaryResponse.of(rs.getLong("id"), rs.getString("title"), rs.getString("original_url"),
                rs.getString("source"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("is_read"),
                ExtractStatus.valueOf(rs.getString("extract_status")),
                SummaryStatus.valueOf(rs.getString("summary_status")),
                FallbackType.valueOf(rs.getString("fallback_type")), rs.getBoolean("has_summary"));
    }
}
