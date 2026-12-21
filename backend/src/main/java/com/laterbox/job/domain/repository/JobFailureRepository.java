package com.laterbox.job.domain.repository;

import com.laterbox.job.domain.enums.JobType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * 작업 실패 처리 SQL(PRD 4.3, Task 039). 작업 갱신은 번호표 조건을 건다(fencing).
 * 글 상태는 job 패키지가 article 코드를 부르지 않도록(backend.md 2절) 테이블을 직접 바꾼다.
 */
@Repository
@RequiredArgsConstructor
public class JobFailureRepository {

    private final JdbcClient jdbcClient;

    /** 번호표가 맞는 실행 중 작업을 대기로 돌리고 재시도 시각을 정한다. 점유 정보는 비운다. */
    public int scheduleRetry(Long jobId, UUID lockToken, String errorType, String lastError, Instant nextRetryAt,
                             Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs
                           SET status = 'PENDING', next_retry_at = :nextRetryAt, error_type = :errorType,
                               last_error = :lastError, worker_id = NULL, lock_token = NULL, lease_until = NULL,
                               updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("nextRetryAt", Timestamp.from(nextRetryAt))
                .param("errorType", errorType)
                .param("lastError", lastError)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }

    /** 번호표가 맞는 실행 중 작업을 최종 실패로 끝낸다. */
    public int markFailed(Long jobId, UUID lockToken, String errorType, String lastError, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs
                           SET status = 'FAILED', error_type = :errorType, last_error = :lastError, updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("errorType", errorType)
                .param("lastError", lastError)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }

    /**
     * 재시도를 기다리는 글을 PRD 4.2 표의 대기 행으로 되돌린다(R-29 해석).
     * 수집: 추출 PENDING·요약 WAITING / 요약: 추출 COMPLETED·요약 PENDING.
     */
    public int markArticleWaiting(Long articleId, JobType jobType, Instant now) {
        String setClause = "extract_status = 'PENDING', summary_status = 'WAITING'";
        if (jobType == JobType.SUMMARIZE) {
            setClause = "extract_status = 'COMPLETED', summary_status = 'PENDING'";
        }
        return updateArticle(articleId, setClause, now);
    }

    /**
     * 최종 실패한 글을 PRD 4.2 표의 실패 행으로 바꾼다.
     * 수집: 추출 FAILED·요약 NOT_AVAILABLE / 요약: 추출 COMPLETED·요약 FAILED(대체 요약은 그대로 둔다).
     */
    public int markArticleFailed(Long articleId, JobType jobType, Instant now) {
        String setClause = "extract_status = 'FAILED', summary_status = 'NOT_AVAILABLE'";
        if (jobType == JobType.SUMMARIZE) {
            setClause = "extract_status = 'COMPLETED', summary_status = 'FAILED'";
        }
        return updateArticle(articleId, setClause, now);
    }

    // 글 상태 두 칸을 함께 바꾼다. setClause는 위 메서드의 고정 문자열만 받는다(사용자 값을 이어 붙이지 않음)
    private int updateArticle(Long articleId, String setClause, Instant now) {
        return jdbcClient.sql("UPDATE articles SET " + setClause + ", updated_at = :now WHERE id = :articleId")
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .update();
    }
}
