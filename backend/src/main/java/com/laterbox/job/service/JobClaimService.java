package com.laterbox.job.service;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobClaimRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.dto.ClaimedJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 작업 가져오기(PRD 4.3, Task 037). 짧은 트랜잭션 하나로 끝내고, 외부 요청·AI 실행은 워커가 트랜잭션 밖에서 한다.
 * 요약은 일괄 처리 시간대 안에서만 가져가고, 시간대 밖에서는 수동 실행(MANUAL) 작업만 가져간다(Task 068).
 * 요약 회로 차단 중에는 수동 실행을 포함해 요약 작업을 가져가지 않는다(PRD 4.5, Task 069). 본문 수집은 계속한다.
 * 시간대는 가져갈 때만 본다. 이미 가져간 작업은 끝 시각이 지나도 끝까지 처리하고 결과를 반영한다:
 * 중간에 끊으면 그때까지의 AI 계산을 버리고 시도 횟수만 잃어, 긴 글은 시간대 끝에 걸릴 때마다 실패할 수 있다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobClaimService {

    private final JobClaimRepository jobClaimRepository;
    private final BatchWindow batchWindow;
    private final CircuitBreakerService circuitBreakerService;
    private final Clock clock;

    /**
     * 그 종류의 작업 하나를 가져간다. 가져갈 것이 없으면 빈 값이다.
     */
    @Transactional
    public Optional<ClaimedJob> claim(JobType jobType, String workerId) {
        Instant now = clock.instant();

        // 1. 삭제된 글의 대기 작업은 가져가지 않고 취소한다
        int cancelled = jobClaimRepository.cancelPendingOfDeletedArticles(jobType, now);
        if (cancelled > 0) {
            log.info("삭제된 글의 대기 작업 취소: jobType={}, count={}", jobType, cancelled);
        }

        // 2. 요약이고 회로 차단 중이면 아무것도 가져가지 않는다. 시도 횟수도 오르지 않는다(PRD 4.5)
        if (jobType == JobType.SUMMARIZE && circuitBreakerService.summaryOpenUntil(now).isPresent()) {
            return Optional.empty();
        }

        // 3. 요약이고 지금이 일괄 처리 시간대 밖이면 수동 실행 작업만 후보로 둔다. 본문 수집은 시간대 제한이 없다
        boolean manualOnly = jobType == JobType.SUMMARIZE && !batchWindow.contains(now);

        // 4. 작업 하나를 잠그고 새 번호표로 실행 중으로 바꾼다
        Optional<ClaimedJob> claimed = jobClaimRepository.claimOne(jobType, manualOnly, workerId, UUID.randomUUID(), now);

        // 5. 같은 트랜잭션에서 글 상태를 실행 중으로 맞춘다. 작업과 글 상태가 따로 보이는 순간이 없게 한다
        if (claimed.isPresent()) {
            ClaimedJob job = claimed.get();
            jobClaimRepository.markArticleProcessing(job.articleId(), jobType, now);
            log.info("작업 가져감: jobId={}, jobType={}, attempt={}, workerId={}",
                    job.id(), jobType, job.attemptCount(), workerId);
        }
        return claimed;
    }
}
