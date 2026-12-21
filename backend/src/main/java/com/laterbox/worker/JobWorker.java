package com.laterbox.worker;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.CompletionOutcome;
import com.laterbox.job.dto.FailureOutcome;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailedException;
import com.laterbox.job.service.JobFailureService;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.JobResultService;
import com.laterbox.job.service.LeaseRecoveryService;
import com.laterbox.job.service.ResultWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * 작업 워커 실행 루프(PRD 4.3, 7.3, Task 041). 가져오기 → 처리 → 결과 반영 또는 실패 처리를 되풀이한다.
 * 이 클래스에는 트랜잭션을 걸지 않는다. 처리기(외부 요청·AI 호출)가 도는 동안 DB 트랜잭션이 열려 있지 않게 하려고,
 * 가져오기·결과 반영·실패 처리는 각각 job 서비스의 짧은 트랜잭션으로 나눴다.
 * 종류마다 예약 메서드가 하나라 같은 종류는 한 번에 하나만 실행된다(요약 동시 1개, PRD 4.3).
 */
@Slf4j
@Component
@EnableConfigurationProperties(WorkerProperties.class)
public class JobWorker {

    private final JobClaimService jobClaimService;
    private final JobResultService jobResultService;
    private final JobFailureService jobFailureService;
    private final LeaseRecoveryService leaseRecoveryService;
    private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class); // 종류별 처리기
    private final Clock clock;
    private final String workerId; // 로그와 jobs.worker_id에 남는 이 서버 프로세스 이름

    public JobWorker(JobClaimService jobClaimService, JobResultService jobResultService,
                     JobFailureService jobFailureService, LeaseRecoveryService leaseRecoveryService,
                     ObjectProvider<JobHandler> handlerProvider, Clock clock) {
        this.jobClaimService = jobClaimService;
        this.jobResultService = jobResultService;
        this.jobFailureService = jobFailureService;
        this.leaseRecoveryService = leaseRecoveryService;
        this.clock = clock;
        this.workerId = ManagementFactory.getRuntimeMXBean().getName();
        // 처리기가 아직 없는 종류(2단계의 본문 수집·요약)도 있으므로 빈 목록을 허용한다
        for (JobHandler handler : handlerProvider) {
            if (handlers.containsKey(handler.jobType())) {
                throw new IllegalStateException("작업 종류마다 처리기는 하나여야 한다: " + handler.jobType());
            }
            handlers.put(handler.jobType(), handler);
        }
    }

    /** 본문 수집 작업을 일감이 없을 때까지 처리한다. 끝나면 설정한 간격 뒤에 다시 본다. */
    @Scheduled(fixedDelayString = "${laterbox.worker.poll-interval}")
    public void runExtract() {
        drain(JobType.EXTRACT);
    }

    /** AI 요약 작업을 일감이 없을 때까지 처리한다. 요약의 일괄 처리 시간대 조건은 가져오기(JobClaimService)가 본다. */
    @Scheduled(fixedDelayString = "${laterbox.worker.poll-interval}")
    public void runSummarize() {
        drain(JobType.SUMMARIZE);
    }

    /** 점유 시간이 지난 작업을 복구한다(Task 040). 서버를 다시 켜면 첫 실행에서 꺼지기 전 작업도 복구된다. */
    @Scheduled(fixedDelayString = "${laterbox.worker.recovery-interval}")
    public void recoverExpired() {
        int recovered = leaseRecoveryService.recoverExpired();
        if (recovered > 0) {
            log.info("만료 작업 복구: count={}", recovered);
        }
    }

    // 쉬지 않고 이어서 처리하다가 일감이 없으면 멈춘다
    private void drain(JobType jobType) {
        while (runOnce(jobType)) {
            // 처리할 것이 있는 동안 계속 돈다
        }
    }

    /**
     * 작업 하나를 가져와 처리한다. 처리했으면 true, 처리기가 없거나 가져갈 작업이 없으면 false다.
     */
    public boolean runOnce(JobType jobType) {
        // 1. 처리기가 없는 종류는 가져가지 않는다(가져가면 실행 없이 점유만 하게 된다)
        JobHandler handler = handlers.get(jobType);
        if (handler == null) {
            return false;
        }

        // 2. 작업 하나를 가져간다(짧은 트랜잭션)
        Optional<ClaimedJob> claimed = jobClaimService.claim(jobType, workerId);
        if (claimed.isEmpty()) {
            return false;
        }
        ClaimedJob job = claimed.get();
        Instant startedAt = clock.instant();

        // 3. 트랜잭션 밖에서 처리한다. 예상한 실패는 실패 처리로, 예상 못한 예외는 작업을 그대로 두어 만료 복구에 맡긴다
        ResultWriter writer;
        try {
            writer = handler.handle(job);
        } catch (JobFailedException e) {
            FailureOutcome outcome = jobFailureService.fail(job, e.getErrorType(), e.getMessage(), e.getRetryAfter());
            log.warn("작업 실패: jobId={}, jobType={}, attempt={}, elapsedMs={}, errorType={}, outcome={}",
                    job.id(), jobType, job.attemptCount(), elapsedMs(startedAt), e.getErrorType(), outcome);
            return true;
        } catch (RuntimeException e) {
            log.error("작업 처리 중 예상 못한 예외, 점유 만료 뒤 복구된다: jobId={}, jobType={}, attempt={}, elapsedMs={}",
                    job.id(), jobType, job.attemptCount(), elapsedMs(startedAt), e);
            return true;
        }

        // 4. 결과를 반영한다(짧은 트랜잭션). 번호표가 바뀌었거나 글이 삭제됐으면 저장하지 않는다
        //    반영 중 예외가 나면 트랜잭션이 통째로 되돌아가 작업은 PROCESSING으로 남고, 점유 만료 뒤 복구된다.
        //    예외를 밖으로 던지면 연달아 처리하던 반복이 멈추므로 여기서 기록하고 다음 작업으로 넘어간다
        CompletionOutcome outcome;
        try {
            outcome = jobResultService.complete(job, writer);
        } catch (RuntimeException e) {
            log.error("결과 반영 중 예상 못한 예외, 점유 만료 뒤 복구된다: jobId={}, jobType={}, attempt={}, elapsedMs={}",
                    job.id(), jobType, job.attemptCount(), elapsedMs(startedAt), e);
            return true;
        }
        log.info("작업 처리: jobId={}, jobType={}, attempt={}, elapsedMs={}, outcome={}",
                job.id(), jobType, job.attemptCount(), elapsedMs(startedAt), outcome);
        return true;
    }

    private long elapsedMs(Instant startedAt) {
        return Duration.between(startedAt, clock.instant()).toMillis();
    }
}
