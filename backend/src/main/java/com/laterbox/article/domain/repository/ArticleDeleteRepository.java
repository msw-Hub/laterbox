package com.laterbox.article.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 글 소프트 삭제 SQL(PRD FR-09, 4.4, Task 059). 부르는 쪽(ArticleDeleteService)의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class ArticleDeleteRepository {

    private final JdbcClient jdbcClient;

    /**
     * 내 글이고 아직 지우지 않았으면 삭제 시각을 찍는다. 바꾼 건수를 돌려준다.
     * 조건에 사용자 ID를 함께 넣으므로 남의 글·없는 글·이미 지운 글은 모두 0건이다(SEC-07).
     */
    public int softDelete(Long articleId, Long userId, Instant now) {
        return jdbcClient.sql("""
                        UPDATE articles SET deleted_at = :now, updated_at = :now
                         WHERE id = :id AND user_id = :userId AND deleted_at IS NULL
                        """)
                .param("now", Timestamp.from(now))
                .param("id", articleId)
                .param("userId", userId)
                .update();
    }
}
