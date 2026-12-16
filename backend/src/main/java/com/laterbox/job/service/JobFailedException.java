package com.laterbox.job.service;

/**
 * 처리기가 예상할 수 있는 실패를 알릴 때 던진다(PRD 4.6 오류 유형). 워커가 받아 실패 처리(Task 039)로 넘긴다.
 * 메시지는 로그와 last_error에 남으므로 비밀 값·본문을 넣지 않는다(SEC-08).
 */
public class JobFailedException extends RuntimeException {

    private final String errorType; // PRD 4.6 오류 유형

    private final String retryAfter; // HTTP_429의 Retry-After 헤더 값(실패 처리가 재시도 시각에 반영한다). 없으면 null

    public JobFailedException(String errorType, String message) {
        this(errorType, message, null);
    }

    public JobFailedException(String errorType, String message, String retryAfter) {
        super(message);
        this.errorType = errorType;
        this.retryAfter = retryAfter;
    }

    public String getRetryAfter() {
        return retryAfter;
    }

    public String getErrorType() {
        return errorType;
    }
}
