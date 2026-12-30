package com.laterbox.article.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 지운 지 오래된 글을 완전히 지우는 SQL(PRD 6.4, Task 114). 부르는 쪽(ArticlePurgeService)의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class ArticlePurgeRepository {

    private final JdbcClient jdbcClient;

    /**
     * 기준 시각까지 지운 글을 오래된 순서로 잠그고 ID를 돌려준다. 지우지 않은 글은 deleted_at이 NULL이라 걸리지 않는다.
     * 다른 쪽이 잠근 글은 기다리지 않고 건너뛴다. 서로 기다리는 교착 상태를 피하고, 다음 실행에서 다시 고르면 되기 때문이다.
     */
    public List<Long> lockExpired(Instant cutoff, int limit) {
        List<Long> ids = jdbcClient.sql("""
                        SELECT id FROM articles
                         WHERE deleted_at <= :cutoff
                         ORDER BY deleted_at, id
                         LIMIT :limit
                           FOR UPDATE SKIP LOCKED
                        """)
                .param("cutoff", Timestamp.from(cutoff))
                .param("limit", limit)
                .query(Long.class)
                .list();
        return new ArrayList<>(ids); // 부르는 쪽이 실행 중인 글을 뺄 수 있게 고칠 수 있는 목록으로 돌려준다
    }

    /** 글에 딸린 태그, AI 요약, 본문을 지운다. */
    public void deleteChildren(List<Long> articleIds) {
        jdbcClient.sql("DELETE FROM article_tags WHERE article_id IN (:ids)").param("ids", articleIds).update();
        jdbcClient.sql("DELETE FROM article_summaries WHERE article_id IN (:ids)").param("ids", articleIds).update();
        jdbcClient.sql("DELETE FROM article_contents WHERE article_id IN (:ids)").param("ids", articleIds).update();
    }

    /** 글을 지우고 건수를 돌려준다. 지우지 않은 글이 잘못 넘어와도 사라지지 않게 삭제 시각을 한 번 더 확인한다. */
    public int deleteArticles(List<Long> articleIds) {
        return jdbcClient.sql("DELETE FROM articles WHERE id IN (:ids) AND deleted_at IS NOT NULL")
                .param("ids", articleIds)
                .update();
    }
}
