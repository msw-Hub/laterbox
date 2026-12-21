package com.laterbox.global.common;

/**
 * 작업 로그에 남길 값의 형식 (PRD 7.3). 작업 큐(2단계)가 이 형식으로 남긴다. 본문과 URL 쿼리는 넣지 않는다(SEC-08).
 * 예: jobId=12 jobType=EXTRACT attempt=2 durationMs=350 errorType=TIMEOUT
 */
public final class JobLogFormat {

    private JobLogFormat() {
    }

    /**
     * 작업 한 번의 처리 결과를 로그 한 줄의 값으로 만든다. 오류가 없으면 errorType은 null이며 "-"로 남긴다.
     */
    public static String of(Long jobId, String jobType, int attempt, long durationMs, String errorType) {
        String error = "-";
        if (errorType != null) {
            error = errorType;
        }
        return "jobId=" + jobId + " jobType=" + jobType + " attempt=" + attempt
                + " durationMs=" + durationMs + " errorType=" + error;
    }
}
