package com.laterbox.job.domain.repository;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ExpiredJob;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * lease 만료 복구 SQL(PRD 4.3, Task 040). 만료된 실행의 번호표를 조건으로 걸어,
 * 그 실행이 늦게 결과를 반영하려 해도(038) 복구 뒤에는 번호표가 맞지 않아 0건이 된다.
 */
@Repository
@RequiredArgsConstructor
public class LeaseRecoveryRepository {

    private static final String LEASE_EXPIRED = "점유 시간 만료"; // 만료 복구로 끝난 실행의 last_error

    private final JdbcClient jdbcClient;

    /**
     * 점유 시간이 지난 실행 중 작업을 잠그고 가져온다. 결과 반영 중이라 잠긴 작업은 건너뛴다(SKIP LOCKED).
     */
    public List<ExpiredJob> lockExpired(Instant now, int limit) {
        return jdbcClient.sql("""
                        SELECT j.id, j.article_id, j.job_type, j.lock_token, j.attempt_count, j.run_mode,
                               a.deleted_at IS NOT NULL AS deleted
                          FROM jobs j
                          JOIN articles a ON a.id = j.article_id
                         WHERE j.status = 'PROCESSING' AND j.lease_until < :now
                         ORDER BY j.lease_until, j.id
                         LIMIT :limit
                           FOR UPDATE OF j, a SKIP LOCKED
                        """)
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query((rs, rowNum) -> new ExpiredJob(rs.getLong("id"), rs.getLong("article_id"),
                        JobType.valueOf(rs.getString("job_type")), rs.getObject("lock_token", UUID.class),
                        rs.getInt("attempt_count"), rs.getString("run_mode"),
                        rs.getBoolean("deleted")))
                .list();
    }

    /** 만료된 실행을 대기로 돌리고 재시도 시각을 정한다. 이전 오류 유형은 그대로 둔다. */
    public int scheduleRetry(Long jobId, UUID lockToken, Instant nextRetryAt, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs
                           SET status = 'PENDING', next_retry_at = :nextRetryAt, last_error = :lastError,
                               worker_id = NULL, lock_token = NULL, lease_until = NULL, updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("nextRetryAt", Timestamp.from(nextRetryAt))
                .param("lastError", LEASE_EXPIRED)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }

    /** 만료된 실행을 최종 실패로 끝낸다. 이전 오류 유형은 그대로 둔다. */
    public int markFailed(Long jobId, UUID lockToken, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET status = 'FAILED', last_error = :lastError, updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("lastError", LEASE_EXPIRED)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }

    /** 만료된 실행을 글 삭제로 취소한다(PRD 4.4, 오류 유형 CANCELLED_BY_DELETE). */
    public int cancelByDelete(Long jobId, UUID lockToken, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE', updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }
}
