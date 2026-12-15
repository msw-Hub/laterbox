package com.laterbox.job.service;

import com.laterbox.job.domain.repository.JobFailureRepository;
import com.laterbox.job.domain.repository.JobResultRepository;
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
 * 요약의 재시도 시각이 일괄 처리 시간대 밖이면 다음 시간대로 미루는 규칙은 Task 068에서 더한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobFailureService {

    private static final int MAX_ERROR_LENGTH = 1000; // last_error에 남길 최대 길이

    private final JobResultRepository jobResultRepository;
    private final JobFailureRepository jobFailureRepository;
    private final Clock clock;

    /**
     * 실행이 실패했음을 반영한다. errorMessage는 로그와 last_error에 남으므로 비밀 값·본문을 넣지 않는다(SEC-08).
     */
    @Transactional
    public FailureOutcome fail(ClaimedJob job, String errorType, String errorMessage) {
        Instant now = clock.instant();
        String lastError = truncate(errorMessage);

        // 1. 아직 이 실행이 주인인지 확인하며 작업과 글을 잠근다. 주인이 아니면 아무것도 바꾸지 않는다
        Optional<Boolean> deleted = jobResultRepository.lockIfOwner(job.id(), job.lockToken());
        if (deleted.isEmpty()) {
            log.warn("늦은 실패 보고 버림(번호표 불일치): jobId={}, jobType={}, attempt={}",
                    job.id(), job.jobType(), job.attemptCount());
            return FailureOutcome.STALE;
        }

        // 2. 글이 삭제됐으면 재시도하지 않고 취소한다
        if (deleted.get()) {
            jobResultRepository.cancelByDelete(job.id(), job.lockToken(), now);
            log.info("삭제된 글의 실패 작업 취소: jobId={}, jobType={}", job.id(), job.jobType());
            return FailureOutcome.CANCELLED_DELETED;
        }

        // 3. 최대 시도 횟수에 닿았으면 최종 실패로 끝내고 글을 실패 행으로 바꾼다
        int maxAttempts = JobRetryPolicy.maxAttempts(errorType);
        if (JobRetryPolicy.isFinal(job.attemptCount(), maxAttempts)) {
            jobFailureRepository.markFailed(job.id(), job.lockToken(), errorType, lastError, now);
            jobFailureRepository.markArticleFailed(job.articleId(), job.jobType(), now);
            log.warn("작업 최종 실패: jobId={}, jobType={}, attempt={}, errorType={}",
                    job.id(), job.jobType(), job.attemptCount(), errorType);
            return FailureOutcome.FAILED;
        }

        // 4. 아니면 재시도 시각을 정해 대기로 돌리고 글을 대기 행으로 되돌린다
        Instant nextRetryAt = now.plus(JobRetryPolicy.retryDelay(job.attemptCount()));
        jobFailureRepository.scheduleRetry(job.id(), job.lockToken(), errorType, lastError, nextRetryAt, now);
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
