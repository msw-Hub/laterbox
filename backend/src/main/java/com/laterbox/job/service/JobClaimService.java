package com.laterbox.job.service;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobClaimRepository;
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
 * 요약의 일괄 처리 시간대 조건은 Task 068에서 더한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobClaimService {

    private final JobClaimRepository jobClaimRepository;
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

        // 2. 작업 하나를 잠그고 새 번호표로 실행 중으로 바꾼다
        Optional<ClaimedJob> claimed = jobClaimRepository.claimOne(jobType, workerId, UUID.randomUUID(), now);

        // 3. 같은 트랜잭션에서 글 상태를 실행 중으로 맞춘다. 작업과 글 상태가 따로 보이는 순간이 없게 한다
        if (claimed.isPresent()) {
            ClaimedJob job = claimed.get();
            jobClaimRepository.markArticleProcessing(job.articleId(), jobType, now);
            log.info("작업 가져감: jobId={}, jobType={}, attempt={}, workerId={}",
                    job.id(), jobType, job.attemptCount(), workerId);
        }
        return claimed;
    }
}
