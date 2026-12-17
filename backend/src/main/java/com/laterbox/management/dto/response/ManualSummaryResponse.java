package com.laterbox.management.dto.response;

import com.laterbox.job.dto.ManualRunResult;

/**
 * 수동 AI 요약 실행 응답(docs/API.md 21번).
 */
public record ManualSummaryResponse(Long articleId, Long jobId, String status, String runMode, boolean paused) {

    public static ManualSummaryResponse from(Long articleId, ManualRunResult result) {
        return new ManualSummaryResponse(articleId, result.jobId(), result.status(), result.runMode(), result.paused());
    }
}
