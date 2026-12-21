package com.laterbox.job.dto;

import java.time.Instant;
import java.util.Map;

/**
 * 작업 큐 관측 값(PRD 7.3). 개수가 없는 칸도 0으로 채워져 있다.
 */
public record JobQueueStatus(
        Map<String, Map<String, Long>> countsByTypeAndStatus, // 유형 → 상태 → 개수. PENDING은 멈춘 작업 제외
        Map<String, Long> pausedBySuspensionCounts,           // 유형 → 이용 중지로 멈춘 대기 작업 수
        Map<String, Long> failedCountsByErrorType,            // 오류 유형 → FAILED 작업 수
        Instant circuitOpenUntil                              // 요약 회로 차단 끝 시각. 닫혀 있으면 null
) {
}
