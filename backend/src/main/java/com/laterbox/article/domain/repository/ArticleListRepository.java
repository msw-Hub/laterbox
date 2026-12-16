package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * 글 목록 SQL(PRD FR-06, 6.2, Task 060). 검색·필터(Task 062·100·067)가 이 쿼리에 조건을 더한다.
 * 정렬은 저장 시각 최신순, 같으면 id가 큰 글 먼저이며 인덱스 ix_articles_user_latest와 같은 순서다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleListRepository {

    private final JdbcClient jdbcClient;

    /** 내 글(삭제 제외) 한 페이지. offset은 long이라 큰 page 값에서도 넘치지 않는다. */
    public List<ArticleSummaryResponse> findPage(Long userId, int size, long offset) {
        return jdbcClient.sql("""
                        SELECT id, title, original_url, source, created_at, is_read,
                               extract_status, summary_status, fallback_type
                          FROM articles
                         WHERE user_id = :userId AND deleted_at IS NULL
                         ORDER BY created_at DESC, id DESC
                         LIMIT :size OFFSET :offset
                        """)
                .param("userId", userId)
                .param("size", size)
                .param("offset", offset)
                .query(new SummaryRowMapper())
                .list();
    }

    /** 내 글(삭제 제외) 전체 개수. */
    public long countActive(Long userId) {
        return jdbcClient.sql("SELECT count(*) FROM articles WHERE user_id = :userId AND deleted_at IS NULL")
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    // 글 한 행을 목록 항목으로 바꾼다
    private static final class SummaryRowMapper implements RowMapper<ArticleSummaryResponse> {
        @Override
        public ArticleSummaryResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
            return ArticleSummaryResponse.of(rs.getLong("id"), rs.getString("title"), rs.getString("original_url"),
                    rs.getString("source"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("is_read"),
                    ExtractStatus.valueOf(rs.getString("extract_status")),
                    SummaryStatus.valueOf(rs.getString("summary_status")),
                    FallbackType.valueOf(rs.getString("fallback_type")));
        }
    }
}
