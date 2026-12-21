package com.laterbox.job.service;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobStatusRepository;
import com.laterbox.job.dto.JobQueueStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 작업 큐 관측(PRD 7.3, Task 070).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobStatusService {

    // jobs.status의 값(PRD 4.3). 응답에 담는 순서다
    private static final List<String> STATUSES = List.of("PENDING", "PROCESSING", "COMPLETED", "FAILED", "CANCELLED");

    // FAILED로 끝날 수 있는 오류 유형 14종(docs/API.md 5.2). CANCELLED_BY_DELETE는 CANCELLED로 끝나 넣지 않는다
    private static final List<String> FAILURE_TYPES = List.of(
            "INVALID_URL", "SSRF_BLOCKED", "UNSUPPORTED_CONTENT_TYPE", "RESPONSE_TOO_LARGE",
            "HTTP_4XX", "HTTP_429", "HTTP_5XX", "HTTP_408", "NETWORK_ERROR", "PARSE_FAILED", "EMPTY_CONTENT",
            "MODEL_TIMEOUT", "MODEL_ERROR", "MODEL_INVALID_OUTPUT");

    private final JobStatusRepository jobStatusRepository;
    private final CircuitBreakerService circuitBreakerService;
    private final Clock clock;

    /** 유형·상태별 개수, 멈춘 작업 수, 실패 유형별 개수, 회로 차단 상태를 돌려준다. */
    public JobQueueStatus read() {
        // 1. 값이 없는 칸도 응답에 나가야 하므로 모두 0으로 먼저 채운다
        Map<String, Map<String, Long>> counts = new LinkedHashMap<>();
        Map<String, Long> paused = new LinkedHashMap<>();
        for (JobType jobType : JobType.values()) {
            counts.put(jobType.name(), zeros(STATUSES));
            paused.put(jobType.name(), 0L);
        }

        // 2. 센 값을 넣는다. 이용 중지로 멈춘 대기 작업은 PENDING에 섞지 않고 따로 담는다
        for (JobStatusRepository.StatusCount row : jobStatusRepository.countByTypeAndStatus()) {
            if (row.paused()) {
                paused.put(row.jobType(), row.count());
            } else {
                counts.get(row.jobType()).put(row.status(), row.count());
            }
        }

        // 3. 최종 실패의 오류 유형별 개수. 14종 밖의 값은 담지 않는다
        Map<String, Long> failed = zeros(FAILURE_TYPES);
        for (JobStatusRepository.ErrorCount row : jobStatusRepository.countFailedByErrorType()) {
            if (failed.containsKey(row.errorType())) {
                failed.put(row.errorType(), row.count());
            }
        }

        // 4. 요약 회로 차단은 지금 열려 있을 때만 끝 시각이 있다
        Instant now = clock.instant();
        Optional<Instant> openUntil = circuitBreakerService.summaryOpenUntil(now);
        return new JobQueueStatus(counts, paused, failed, openUntil.orElse(null));
    }

    // 정한 순서대로 0이 든 표를 만든다
    private static Map<String, Long> zeros(List<String> keys) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (String key : keys) {
            map.put(key, 0L);
        }
        return map;
    }
}
