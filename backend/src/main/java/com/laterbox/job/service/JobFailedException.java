package com.laterbox.job.service;

/**
 * 처리기가 예상할 수 있는 실패를 알릴 때 던진다(PRD 4.6 오류 유형). 워커가 받아 실패 처리(Task 039)로 넘긴다.
 * 메시지는 로그와 last_error에 남으므로 비밀 값·본문을 넣지 않는다(SEC-08).
 */
public class JobFailedException extends RuntimeException {

    private final String errorType; // PRD 4.6 오류 유형

    public JobFailedException(String errorType, String message) {
        super(message);
        this.errorType = errorType;
    }

    public String getErrorType() {
        return errorType;
    }
}
