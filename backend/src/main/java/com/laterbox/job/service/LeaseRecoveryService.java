package com.laterbox.job.service;

import com.laterbox.job.domain.repository.JobFailureRepository;
import com.laterbox.job.domain.repository.LeaseRecoveryRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.domain.rule.JobRetryPolicy;
import com.laterbox.job.dto.ExpiredJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * lease 만료 복구(PRD 4.3, 4.4, Task 040). 서버가 강제 종료돼 실행 중으로 남은 작업을 다시 돌린다.
 * 만료로 끝난 실행도 1회 시도로 센다(시도 횟수는 가져갈 때 이미 올라 있음). 그래서 강제 종료가 반복돼도 4회에서 멈춘다.
 * 주기적으로 부르는 일은 워커 루프(Task 041)가 맡는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LeaseRecoveryService {

    private static final int BATCH_SIZE = 100; // 한 번에 복구할 최대 작업 수

    private final LeaseRecoveryRepository leaseRecoveryRepository;
    private final JobFailureRepository jobFailureRepository;
    private final BatchWindow batchWindow;
    private final Clock clock;

    /**
     * 점유 시간이 지난 작업을 복구하고 복구한 수를 돌려준다.
     */
    @Transactional
    public int recoverExpired() {
        Instant now = clock.instant();

        // 1. 만료된 작업과 그 글을 잠그고 가져온다
        List<ExpiredJob> expiredJobs = leaseRecoveryRepository.lockExpired(now, BATCH_SIZE);
        for (ExpiredJob job : expiredJobs) {
            // 2. 글이 삭제됐으면 다시 시도하지 않고 취소한다
            if (job.articleDeleted()) {
                leaseRecoveryRepository.cancelByDelete(job.id(), job.lockToken(), now);
                log.info("만료 복구: 삭제된 글이라 취소: jobId={}, jobType={}", job.id(), job.jobType());
                continue;
            }

            // 3. 시도 횟수를 다 썼으면 최종 실패, 글은 실패 행(039와 같은 경로)
            if (JobRetryPolicy.isFinal(job.attemptCount(), JobRetryPolicy.DEFAULT_MAX_ATTEMPTS)) {
                leaseRecoveryRepository.markFailed(job.id(), job.lockToken(), now);
                jobFailureRepository.markArticleFailed(job.articleId(), job.jobType(), now);
                log.warn("만료 복구: 최종 실패: jobId={}, jobType={}, attempt={}",
                        job.id(), job.jobType(), job.attemptCount());
                continue;
            }

            // 4. 아니면 실패 뒤 재시도와 같은 간격으로 대기로 돌리고 글은 대기 행으로
            //    자동 실행 요약은 그 시각이 일괄 처리 시간대 밖이면 다음 시간대 시작으로 미룬다(PRD 4.3)
            Instant nextRetryAt = now.plus(JobRetryPolicy.retryDelay(job.attemptCount()));
            nextRetryAt = batchWindow.adjustRetryAt(job.jobType(), job.runMode(), nextRetryAt);
            leaseRecoveryRepository.scheduleRetry(job.id(), job.lockToken(), nextRetryAt, now);
            jobFailureRepository.markArticleWaiting(job.articleId(), job.jobType(), now);
            log.warn("만료 복구: 재시도 예약: jobId={}, jobType={}, attempt={}, nextRetryAt={}",
                    job.id(), job.jobType(), job.attemptCount(), nextRetryAt);
        }
        return expiredJobs.size();
    }
}
