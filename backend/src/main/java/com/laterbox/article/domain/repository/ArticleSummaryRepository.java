package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.enums.ExtractStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * AI 요약(article_summaries)과 태그(article_tags) SQL. 쓰기는 결과 반영이나 본문 직접 넣기의 트랜잭션 안에서 불린다.
 * 스스로는 트랜잭션을 열지 않아 부르는 쪽의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleSummaryRepository {

    private final JdbcClient jdbcClient;

    /** 화면에 보여 줄 저장된 요약. partial은 본문 앞부분 기반인지다. */
    public record StoredSummary(List<String> lines, boolean partial) {
    }

    /** 요약을 저장한다. 이미 있으면 모든 값을 덮어쓴다(요약한 시각 포함). */
    public void upsertSummary(Long articleId, List<String> lines, boolean partial, String model,
                              int promptTokens, int outputTokens, long durationMs, Instant now) {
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
                        INSERT INTO article_summaries (article_id, line1, line2, line3, line4, line5, is_partial, model,
                                                       prompt_tokens, output_tokens, duration_ms, created_at)
                        VALUES (:articleId, :line1, :line2, :line3, :line4, :line5, :partial, :model,
                                :promptTokens, :outputTokens, :durationMs, :now)
                        ON CONFLICT (article_id) DO UPDATE
                           SET line1 = EXCLUDED.line1, line2 = EXCLUDED.line2, line3 = EXCLUDED.line3,
                               line4 = EXCLUDED.line4, line5 = EXCLUDED.line5,
                               is_partial = EXCLUDED.is_partial, model = EXCLUDED.model,
                               prompt_tokens = EXCLUDED.prompt_tokens, output_tokens = EXCLUDED.output_tokens,
                               duration_ms = EXCLUDED.duration_ms, created_at = EXCLUDED.created_at
                        """)
                .param("articleId", articleId)
                .param("line1", lines.get(0))
                .param("line2", lines.get(1))
                .param("line3", lines.get(2))
                .param("line4", line4, Types.VARCHAR)
                .param("line5", line5, Types.VARCHAR)
                .param("partial", partial)
                .param("model", model)
                .param("promptTokens", promptTokens)
                .param("outputTokens", outputTokens)
                .param("durationMs", durationMs)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 태그 하나를 넣는다. position은 1부터다. */
    public void insertTag(Long articleId, int position, String name) {
        jdbcClient.sql("INSERT INTO article_tags (article_id, position, name) VALUES (:articleId, :position, :name)")
                .param("articleId", articleId)
                .param("position", position)
                .param("name", name)
                .update();
    }

    /** 그 글의 태그를 모두 지운다. */
    public void deleteTags(Long articleId) {
        jdbcClient.sql("DELETE FROM article_tags WHERE article_id = :articleId")
                .param("articleId", articleId)
                .update();
    }

    /** 그 글의 요약을 지운다. */
    public void deleteSummary(Long articleId) {
        jdbcClient.sql("DELETE FROM article_summaries WHERE article_id = :articleId")
                .param("articleId", articleId)
                .update();
    }

    /**
     * 요약이 끝난 글의 상태를 PRD 4.2 표의 완료 행으로 바꾼다. 삭제된 글은 건드리지 않으며, 바꾼 건수를 돌려준다.
     */
    public int markSummarized(Long articleId, Instant now) {
        return jdbcClient.sql("""
                        UPDATE articles SET extract_status = 'COMPLETED', summary_status = 'COMPLETED', updated_at = :now
                         WHERE id = :articleId AND deleted_at IS NULL
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 지우지 않은 글의 행을 잠그고 추출 상태를 읽는다. 없는 글·삭제한 글은 빈 값이다.
     * 관리자의 수동 요약(PRD 4.3)만 쓰므로 주인 조건이 없다. 공개 포트의 글 요청에는 쓰지 않는다(SEC-07).
     */
    public Optional<ExtractStatus> lockExtractStatus(Long articleId) {
        return jdbcClient.sql("""
                        SELECT extract_status FROM articles WHERE id = :articleId AND deleted_at IS NULL FOR UPDATE
                        """)
                .param("articleId", articleId)
                .query(ExtractStatus.class)
                .optional();
    }

    /** 요약을 다시 예약한 글의 상태를 PRD 4.2 표의 AI 요약 대기 행으로 바꾼다. */
    public void markSummaryWaiting(Long articleId, Instant now) {
        jdbcClient.sql("""
                        UPDATE articles SET extract_status = 'COMPLETED', summary_status = 'PENDING', updated_at = :now
                         WHERE id = :articleId
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 저장된 요약. 없으면 빈 값이다. 주인 확인은 부르는 쪽이 먼저 한다. */
    public Optional<StoredSummary> findSummary(Long articleId) {
        return jdbcClient.sql("""
                        SELECT line1, line2, line3, line4, line5, is_partial FROM article_summaries WHERE article_id = :articleId
                        """)
                .param("articleId", articleId)
                .query((rs, rowNum) -> {
                    List<String> lines = new ArrayList<>();
                    for (int number = 1; number <= 5; number++) {
                        String line = rs.getString("line" + number);
                        if (line != null) {
                            lines.add(line);
                        }
                    }
                    return new StoredSummary(lines, rs.getBoolean("is_partial"));
                })
                .optional();
    }

    /** 태그 이름을 position 순서로 돌려준다. 주인 확인은 부르는 쪽이 먼저 한다. */
    public List<String> findTagNames(Long articleId) {
        return jdbcClient.sql("SELECT name FROM article_tags WHERE article_id = :articleId ORDER BY position")
                .param("articleId", articleId)
                .query(String.class)
                .list();
    }

    /**
     * 여러 글의 태그를 한 번에 읽어 글 ID별 position 순 목록으로 돌려준다. 태그가 없는 글은 담지 않는다.
     * articleIds는 비어 있으면 안 되고(IN () 문법 오류), 주인 확인은 부르는 쪽이 먼저 한다.
     */
    public Map<Long, List<String>> findTagNamesByArticleIds(List<Long> articleIds) {
        List<TagRow> rows = jdbcClient.sql("""
                        SELECT article_id, name FROM article_tags
                         WHERE article_id IN (:articleIds)
                         ORDER BY article_id, position
                        """)
                .param("articleIds", articleIds)
                .query((rs, rowNum) -> new TagRow(rs.getLong("article_id"), rs.getString("name")))
                .list();

        Map<Long, List<String>> tagsByArticle = new HashMap<>();
        for (TagRow row : rows) {
            List<String> names = tagsByArticle.get(row.articleId());
            if (names == null) {
                names = new ArrayList<>();
                tagsByArticle.put(row.articleId(), names);
            }
            names.add(row.name());
        }
        return tagsByArticle;
    }

    private record TagRow(Long articleId, String name) {
    }
}
