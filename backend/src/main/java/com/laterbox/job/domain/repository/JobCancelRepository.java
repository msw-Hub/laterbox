package com.laterbox.job.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 글 삭제에 따른 작업 취소 SQL(PRD 4.4, Task 059). 부르는 쪽의 트랜잭션에 참여한다.
 */
@Repository
@RequiredArgsConstructor
public class JobCancelRepository {

    private final JdbcClient jdbcClient;

    /**
     * 그 글의 대기(PENDING) 작업을 모두 취소한다. 실행 중(PROCESSING) 작업은 건드리지 않는다:
     * 결과 반영·재시도 예약·점유 만료 복구에서 삭제를 확인해 취소한다(PRD 4.4).
     */
    public int cancelPendingOfArticle(Long articleId, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE', updated_at = :now
                         WHERE article_id = :articleId AND status = 'PENDING'
                        """)
                .param("now", Timestamp.from(now))
                .param("articleId", articleId)
                .update();
    }
}
