package com.laterbox.job.domain.repository;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 작업 가져오기(claim) SQL(PRD 4.3). 글 상태도 같은 트랜잭션에서 SQL로 바꾼다.
 * job 패키지가 article 코드를 부르지 않는 규칙(backend.md 2절)을 지키려고 Java 호출 대신 테이블을 직접 갱신한다.
 */
@Repository
@RequiredArgsConstructor
public class JobClaimRepository {

    private final JdbcClient jdbcClient;

    /**
     * 삭제된 글에 남은 대기 작업을 취소한다(PRD 4.4). 가져오기 전에 치워서 가져갈 후보에서 빠지게 한다.
     */
    public int cancelPendingOfDeletedArticles(JobType jobType, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs j SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE', updated_at = :now
                          FROM articles a
                         WHERE a.id = j.article_id AND a.deleted_at IS NOT NULL
                           AND j.job_type = :jobType AND j.status = 'PENDING'
                        """)
                .param("jobType", jobType.name())
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 가져갈 수 있는 작업 하나를 잠그고 실행 중으로 바꾼다. 없으면 빈 값이다.
     * 다른 워커가 잠근 행은 기다리지 않고 건너뛰므로(SKIP LOCKED) 같은 작업을 둘이 가져가지 않는다.
     * 작업과 글을 함께 잠근다. 글 삭제처럼 글을 먼저 잠근 트랜잭션이 있으면 기다리지 않고 건너뛴다:
     * 작업만 잠그고 나중에 글을 잠그면, 글 → 작업 순서로 잠그는 삭제와 서로 기다리는 교착 상태가 된다(Task 059 검수).
     * 이용 중지된 회원의 글은 후보에서 빼기만 하고 작업은 그대로 둔다(PRD 4.3, 결정 2026-12-13).
     * manualOnly가 true면 수동 실행(MANUAL) 작업만 후보다. 일괄 처리 시간대 밖의 요약에 쓴다(PRD 4.3).
     */
    public Optional<ClaimedJob> claimOne(JobType jobType, boolean manualOnly, String workerId, UUID lockToken,
                                         Instant now) {
        Instant leaseUntil = now.plus(jobType.getLease());
        return jdbcClient.sql("""
                        WITH candidate AS (
                            SELECT j.id
                              FROM jobs j
                              JOIN articles a ON a.id = j.article_id
                              JOIN users u ON u.id = a.user_id
                             WHERE j.job_type = :jobType
                               AND j.status = 'PENDING'
                               AND j.next_retry_at <= :now
                               AND (:manualOnly = false OR j.run_mode = 'MANUAL')
                               AND a.deleted_at IS NULL
                               AND u.status = 'APPROVED'
                             ORDER BY j.next_retry_at, j.id
                             LIMIT 1
                               FOR UPDATE OF j, a SKIP LOCKED
                        )
                        UPDATE jobs
                           SET status = 'PROCESSING', worker_id = :workerId, lock_token = :lockToken,
                               lease_until = :leaseUntil, attempt_count = attempt_count + 1, updated_at = :now
                          FROM candidate
                         WHERE jobs.id = candidate.id
                        RETURNING jobs.id, jobs.article_id, jobs.attempt_count, jobs.run_mode
                        """)
                .param("jobType", jobType.name())
                .param("manualOnly", manualOnly)
                .param("now", Timestamp.from(now))
                .param("workerId", workerId)
                .param("lockToken", lockToken)
                .param("leaseUntil", Timestamp.from(leaseUntil))
                .query((rs, rowNum) -> new ClaimedJob(rs.getLong("id"), rs.getLong("article_id"), jobType, lockToken,
                        rs.getInt("attempt_count"), leaseUntil, rs.getString("run_mode")))
                .optional();
    }

    /**
     * 가져간 작업에 맞춰 글 상태를 PRD 4.2 표의 실행 중 행으로 바꾼다.
     * 수집: 추출 PROCESSING·요약 WAITING / 요약: 추출 COMPLETED·요약 PROCESSING.
     */
    public int markArticleProcessing(Long articleId, JobType jobType, Instant now) {
        String setClause = "extract_status = 'PROCESSING', summary_status = 'WAITING'";
        if (jobType == JobType.SUMMARIZE) {
            setClause = "extract_status = 'COMPLETED', summary_status = 'PROCESSING'";
        }
        return jdbcClient.sql("UPDATE articles SET " + setClause + ", updated_at = :now WHERE id = :articleId")
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }
}
