package com.laterbox.job.service;

import com.laterbox.job.domain.repository.ManualRunRepository;
import com.laterbox.job.dto.ManualRunResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * 수동 AI 요약 실행의 작업 처리(PRD 4.3 "수동 실행", Task 070). article 쪽이 job을 부르는 한 방향이다(backend.md 2절).
 */
@Service
@RequiredArgsConstructor
public class ManualSummaryJobService {

    private final ManualRunRepository manualRunRepository;

    /**
     * 그 글의 요약 작업을 수동 실행으로 예약한다. 부르는 쪽이 글 행을 먼저 잠근 트랜잭션이어야 한다(글 → 작업 순서).
     * 대기 작업이 있으면 그것을 바꾸고, 실행 중이면 그대로 두고, 둘 다 없으면 새로 만든다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ManualRunResult reserve(Long articleId, Instant now) {
        // 1. 대기 작업이 있으면 새로 만들지 않고 수동 실행·지금 실행으로 바꾼다
        Optional<Long> jobId = manualRunRepository.makePendingManual(articleId, now);
        if (jobId.isEmpty()) {
            // 2. 이미 실행 중이면 아무것도 바꾸지 않고 그 작업을 알려 준다
            Optional<ManualRunResult> processing = manualRunRepository.findProcessing(articleId);
            if (processing.isPresent()) {
                return processing.get();
            }
            // 3. 살아 있는 작업이 없으면(실패 뒤 재실행, 재요약) 새로 만든다. 글을 잠근 동안이라 겹쳐 만들어질 수 없다
            jobId = manualRunRepository.insertManual(articleId, now);
            if (jobId.isEmpty()) {
                throw new IllegalStateException("수동 요약 작업을 만들지 못함: articleId=" + articleId);
            }
        }

        // 4. 글 주인이 승인 상태가 아니면 예약은 남지만 가져가지 않으므로 멈춤이라고 알린다
        boolean paused = !manualRunRepository.isOwnerApproved(articleId);
        return new ManualRunResult(jobId.get(), "PENDING", "MANUAL", paused);
    }
}
