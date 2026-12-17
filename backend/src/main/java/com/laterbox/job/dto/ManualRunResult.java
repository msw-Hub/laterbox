package com.laterbox.job.dto;

/**
 * 수동 요약 실행 요청의 결과(docs/API.md 21번).
 */
public record ManualRunResult(
        Long jobId,
        String status,   // PENDING(예약함), PROCESSING(이미 실행 중)
        String runMode,  // AUTO, MANUAL
        boolean paused   // 글 주인의 이용 중지로 작업이 멈춰 있는지
) {
}
