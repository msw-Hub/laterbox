package com.laterbox.job.service;

import com.laterbox.job.domain.repository.JobResultRepository;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.CompletionOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * 작업 결과 반영(PRD 4.3 결과 반영, 4.4, Task 038). 본문 수집과 AI 요약이 같은 경로로 쓴다.
 * 점유 시간이 끝나 다른 실행이 작업을 가져간 뒤 늦게 끝난 이전 실행의 결과는 번호표가 달라 저장되지 않는다.
 * 이용 중지 여부는 보지 않는다. 중지할 때 실행 중이던 작업은 끝까지 처리하고 결과를 반영한다(결정 2026-12-13).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobResultService {

    private final JobResultRepository jobResultRepository;
    private final Clock clock;

    /**
     * 실행 결과를 반영한다. writer는 번호표와 삭제 확인을 통과했을 때만 같은 트랜잭션 안에서 불린다.
     */
    @Transactional
    public CompletionOutcome complete(ClaimedJob job, ResultWriter writer) {
        Instant now = clock.instant();

        // 1. 아직 이 실행이 주인인지 확인하며 작업과 글을 잠근다. 주인이 아니면 아무것도 저장하지 않는다
        Optional<Boolean> deleted = jobResultRepository.lockIfOwner(job.id(), job.lockToken());
        if (deleted.isEmpty()) {
            log.warn("늦은 결과 버림(번호표 불일치): jobId={}, jobType={}, attempt={}",
                    job.id(), job.jobType(), job.attemptCount());
            return CompletionOutcome.STALE;
        }

        // 2. 그사이 글이 삭제됐으면 결과를 버리고 작업을 취소한다
        if (deleted.get()) {
            jobResultRepository.finish(job.id(), job.lockToken(), "CANCELLED", now);
            log.info("삭제된 글의 결과 버림: jobId={}, jobType={}", job.id(), job.jobType());
            return CompletionOutcome.CANCELLED_DELETED;
        }

        // 3. 결과를 글에 저장하고 작업을 끝낸다. 잠금을 쥐고 있어 갱신은 반드시 1건이다
        writer.write(job.articleId());
        jobResultRepository.finish(job.id(), job.lockToken(), "COMPLETED", now);
        log.info("작업 완료: jobId={}, jobType={}, attempt={}", job.id(), job.jobType(), job.attemptCount());
        return CompletionOutcome.COMPLETED;
    }
}
