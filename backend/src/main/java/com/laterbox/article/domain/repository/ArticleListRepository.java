package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.ReadStatus;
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
 * 글 목록·검색 SQL(PRD FR-06, FR-08, 6.2, Task 060·062). 읽음 필터(Task 100)와 태그 필터(Task 067)가 조건을 더한다.
 * 본문 검색(FR-10)은 별도 테이블이라 쿼리를 따로 둔다.
 * 정렬은 저장 시각 최신순, 같으면 id가 큰 글 먼저이며 인덱스 ix_articles_user_latest와 같은 순서다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleListRepository {

    private final JdbcClient jdbcClient;

    /**
     * 내 글(삭제 제외) 한 페이지. keywordPattern이 null이면 검색하지 않고, readStatus가 ALL이면 읽음 여부를 거르지 않고,
     * tag가 null이면 태그로 거르지 않는다. offset은 long이라 큰 page 값에서도 넘치지 않는다. 항목의 tags는 비어 있다.
     */
    public List<ArticleSummaryResponse> findPage(Long userId, String keywordPattern, ReadStatus readStatus, String tag,
                                                 int size, long offset) {
        // has_summary: 요약 행이 있어야 summaryType이 AI다(읽기 API와 같은 기준). 왕복을 늘리지 않으려고 함께 읽는다
        String sql = "SELECT id, title, original_url, source, created_at, is_read, "
                + "extract_status, summary_status, fallback_type, "
                + "EXISTS (SELECT 1 FROM article_summaries s WHERE s.article_id = articles.id) AS has_summary "
                + whereClause(keywordPattern, readStatus, tag)
                + " ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset";
        JdbcClient.StatementSpec statement = jdbcClient.sql(sql)
                .param("userId", userId)
                .param("size", size)
                .param("offset", offset);
        if (keywordPattern != null) {
            statement = statement.param("pattern", keywordPattern);
        }
        if (tag != null) {
            statement = statement.param("tag", tag);
        }
        return statement.query(new SummaryRowMapper()).list();
    }

    /** 조건에 맞는 내 글(삭제 제외) 개수. 검색어·태그가 null이고 readStatus가 ALL이면 내 전체 글 수다. */
    public long count(Long userId, String keywordPattern, ReadStatus readStatus, String tag) {
        JdbcClient.StatementSpec statement = jdbcClient
                .sql("SELECT count(*) " + whereClause(keywordPattern, readStatus, tag))
                .param("userId", userId);
        if (keywordPattern != null) {
            statement = statement.param("pattern", keywordPattern);
        }
        if (tag != null) {
            statement = statement.param("tag", tag);
        }
        return statement.query(Long.class).single();
    }

    // 모든 조회가 같은 조건을 쓴다. 사용자와 삭제 여부는 항상 걸고(SEC-07), 다른 조건은 AND로 덧붙인다.
    // 조건 안에 OR가 있으면 반드시 괄호로 묶는다. SQL에는 값을 이어 붙이지 않고 조건 글자만 붙인다
    private String whereClause(String keywordPattern, ReadStatus readStatus, String tag) {
        String where = " FROM articles WHERE user_id = :userId AND deleted_at IS NULL";
        if (keywordPattern != null) {
            // Java의 '\\'는 SQL에서 역슬래시 하나다
            where += " AND (title ILIKE :pattern ESCAPE '\\' OR source ILIKE :pattern ESCAPE '\\')";
        }
        if (readStatus == ReadStatus.UNREAD) {
            where += " AND is_read = false";
        }
        if (readStatus == ReadStatus.READ) {
            where += " AND is_read = true";
        }
        if (tag != null) {
            // 요약이 끝난 글의 태그만 걸린다. 다시 요약을 기다리거나 실패한 글에 남은 옛 태그는 제외한다.
            // 대소문자는 구분하지 않는다(Java와 java는 같은 태그, 저장은 AI가 쓴 그대로, 2026-12-18)
            // JOIN 대신 EXISTS라 글이 중복되지 않아 개수와 페이지가 어긋나지 않는다
            where += " AND summary_status = 'COMPLETED' AND EXISTS (SELECT 1 FROM article_tags t"
                    + " JOIN article_summaries s ON s.article_id = t.article_id"
                    + " WHERE t.article_id = articles.id AND lower(t.name) = lower(:tag))";
        }
        return where;
    }

    // 글 한 행을 목록 항목으로 바꾼다
    private static final class SummaryRowMapper implements RowMapper<ArticleSummaryResponse> {
        @Override
        public ArticleSummaryResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
            return ArticleSummaryResponse.of(rs.getLong("id"), rs.getString("title"), rs.getString("original_url"),
                    rs.getString("source"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("is_read"),
                    ExtractStatus.valueOf(rs.getString("extract_status")),
                    SummaryStatus.valueOf(rs.getString("summary_status")),
                    FallbackType.valueOf(rs.getString("fallback_type")), rs.getBoolean("has_summary"));
        }
    }
}
