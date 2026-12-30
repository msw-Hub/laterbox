package com.laterbox.job.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 글을 완전히 지울 때 작업을 정리하는 SQL(PRD 6.4, Task 114). 부르는 쪽의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class JobPurgeRepository {

    private final JdbcClient jdbcClient;

    /**
     * 실행 중(PROCESSING)인 작업이 있는 글의 ID를 찾는다. 지운 글의 작업은 새로 가져가지 않으므로(PRD 4.4)
     * 여기서 걸리지 않은 글이 지우는 도중에 실행 중으로 바뀌지는 않는다.
     */
    public List<Long> findArticleIdsInProcessing(List<Long> articleIds) {
        return jdbcClient.sql("""
                        SELECT DISTINCT article_id FROM jobs
                         WHERE article_id IN (:ids) AND status = 'PROCESSING'
                        """)
                .param("ids", articleIds)
                .query(Long.class)
                .list();
    }

    /** 글들의 작업을 상태와 관계없이 모두 지우고 건수를 돌려준다. */
    public int deleteOfArticles(List<Long> articleIds) {
        return jdbcClient.sql("DELETE FROM jobs WHERE article_id IN (:ids)").param("ids", articleIds).update();
    }
}
