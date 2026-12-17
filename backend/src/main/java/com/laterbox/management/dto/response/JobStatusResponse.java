package com.laterbox.management.dto.response;

import com.laterbox.job.dto.JobQueueStatus;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * 작업 큐 상태 조회 응답(docs/API.md 20번).
 */
public record JobStatusResponse(
        Map<String, Map<String, Long>> countsByTypeAndStatus,
        Map<String, Long> pausedBySuspensionCounts,
        Map<String, Long> failedCountsByErrorType,
        CircuitBreaker circuitBreaker
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 요약 회로 차단 상태. 열려 있지 않으면 openUntil은 null이다. */
    public record CircuitBreaker(boolean open, OffsetDateTime openUntil) {
    }

    public static JobStatusResponse from(JobQueueStatus status) {
        boolean open = status.circuitOpenUntil() != null;
        OffsetDateTime openUntil = null;
        if (open) {
            // 계약의 시각 형식(초까지, +09:00, docs/API.md 1.4)에 맞춘다
            openUntil = status.circuitOpenUntil().truncatedTo(ChronoUnit.SECONDS).atZone(SEOUL).toOffsetDateTime();
        }
        return new JobStatusResponse(status.countsByTypeAndStatus(), status.pausedBySuspensionCounts(),
                status.failedCountsByErrorType(), new CircuitBreaker(open, openUntil));
    }
}
