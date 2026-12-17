package com.laterbox.job.service;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobFailureRepository;
import com.laterbox.job.domain.repository.JobResultRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.domain.rule.JobRetryPolicy;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.FailureOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * 작업 실패 처리와 재시도 예약(PRD 4.3, 4.4, Task 039). 결과 반영과 같은 번호표·삭제 확인을 거친다.
 * 요약이 모델 타임아웃으로 실패하면 요약 회로 차단을 연다(PRD 4.5, Task 069).
 * 자동 실행 요약의 재시도 시각이 일괄 처리 시간대 밖이면 다음 시간대로 미룬다(Task 068).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobFailureService {

    private static final int MAX_ERROR_LENGTH = 1000; // last_error에 남길 최대 길이

    private static final String CANCELLED_BY_DELETE = "CANCELLED_BY_DELETE";
    private static final String MODEL_TIMEOUT = "MODEL_TIMEOUT"; // 회로 차단을 여는 유일한 오류 유형

    private final JobResultRepository jobResultRepository;
    private final JobFailureRepository jobFailureRepository;
    private final BatchWindow batchWindow;
    private final CircuitBreakerService circuitBreakerService;
    private final Clock clock;

    /** Retry-After가 없는 실패를 반영한다. 잠금을 쓰므로 읽기 전용이 아닌 트랜잭션을 건다. */
    @Transactional
    public FailureOutcome fail(ClaimedJob job, String errorType, String errorMessage) {
        return fail(job, errorType, errorMessage, null);
    }

    /**
     * 실행이 실패했음을 반영한다. errorMessage는 로그와 last_error에 남으므로 비밀 값·본문을 넣지 않는다(SEC-08).
     * retryAfter는 HTTP_429 응답의 Retry-After 헤더 원문이다. 없으면 null.
     */
    @Transactional
    public FailureOutcome fail(ClaimedJob job, String errorType, String errorMessage, String retryAfter) {
        Instant now = clock.instant();
        String lastError = truncate(errorMessage);

        // 1. 요약의 모델 타임아웃이면 먼저 회로 차단을 연다(PRD 4.5). 늦은 보고이거나 글이 삭제됐어도
        //    모델이 느린 것은 사실이고 추론이 아직 돌 수 있으므로, 번호표·삭제 확인보다 앞에 둔다
        if (job.jobType() == JobType.SUMMARIZE && MODEL_TIMEOUT.equals(errorType)) {
            circuitBreakerService.openSummary(errorType, now);
        }

        // 2. 아직 이 실행이 주인인지 확인하며 작업과 글을 잠근다. 주인이 아니면 아무것도 바꾸지 않는다
        Optional<Boolean> deleted = jobResultRepository.lockIfOwner(job.id(), job.lockToken());
        if (deleted.isEmpty()) {
            log.warn("늦은 실패 보고 버림(번호표 불일치): jobId={}, jobType={}, attempt={}",
                    job.id(), job.jobType(), job.attemptCount());
            return FailureOutcome.STALE;
        }

        // 3. 글이 삭제됐거나 처리기가 삭제 취소를 알렸으면 재시도하지 않고 취소한다. 글 상태는 건드리지 않는다
        if (deleted.get() || CANCELLED_BY_DELETE.equals(errorType)) {
            jobResultRepository.cancelByDelete(job.id(), job.lockToken(), now);
            log.info("삭제된 글의 실패 작업 취소: jobId={}, jobType={}", job.id(), job.jobType());
            return FailureOutcome.CANCELLED_DELETED;
        }

        // 4. 모르는 오류 유형은 경고를 남기고 DB에는 빈 값으로 저장한다.
        //    jobs.error_type은 PRD 4.6의 15종만 허용(ck_jobs_error_type)하므로 그대로 넣으면 저장이 통째로 되돌아간다.
        //    원래 이름은 last_error 앞에 붙여 남긴다
        String storedType = errorType;
        if (!JobRetryPolicy.isKnownType(errorType)) {
            log.warn("모르는 오류 유형, 기본 시도 횟수 적용: jobId={}, errorType={}", job.id(), errorType);
            storedType = null;
            lastError = truncate("[" + errorType + "] " + errorMessage);
        }

        // 5. 최대 시도 횟수(오류 유형별, PRD 4.6)에 닿았으면 최종 실패로 끝내고 글을 실패 행으로 바꾼다
        int maxAttempts = JobRetryPolicy.maxAttempts(errorType);
        if (JobRetryPolicy.isFinal(job.attemptCount(), maxAttempts)) {
            jobFailureRepository.markFailed(job.id(), job.lockToken(), storedType, lastError, now);
            jobFailureRepository.markArticleFailed(job.articleId(), job.jobType(), now);
            log.warn("작업 최종 실패: jobId={}, jobType={}, attempt={}, errorType={}",
                    job.id(), job.jobType(), job.attemptCount(), errorType);
            return FailureOutcome.FAILED;
        }

        // 6. 아니면 재시도 시각(429는 Retry-After 반영)을 정해 대기로 돌리고 글을 대기 행으로 되돌린다
        Instant nextRetryAt = JobRetryPolicy.nextRetryAt(job.attemptCount(), errorType, retryAfter, now);
        //    자동 실행 요약은 그 시각이 일괄 처리 시간대 밖이면 다음 시간대 시작으로 미룬다(PRD 4.3)
        nextRetryAt = batchWindow.adjustRetryAt(job.jobType(), job.runMode(), nextRetryAt);
        jobFailureRepository.scheduleRetry(job.id(), job.lockToken(), storedType, lastError, nextRetryAt, now);
        jobFailureRepository.markArticleWaiting(job.articleId(), job.jobType(), now);
        log.warn("작업 실패, 재시도 예약: jobId={}, jobType={}, attempt={}, errorType={}, nextRetryAt={}",
                job.id(), job.jobType(), job.attemptCount(), errorType, nextRetryAt);
        return FailureOutcome.RETRY_SCHEDULED;
    }

    // last_error가 끝없이 길어지지 않게 자른다
    private static String truncate(String message) {
        if (message == null || message.length() <= MAX_ERROR_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_ERROR_LENGTH);
    }
}
