package com.laterbox.infra.http;

/**
 * 외부 URL 수집 실패. 실패 이유({@link FetchError})를 담는다. 메시지에는 쿼리스트링·본문을 넣지 않는다(SEC-08).
 */
public class FetchException extends Exception {

    private final FetchError error;       // 실패 이유(PRD 4.6 error_type)
    private final String retryAfter;      // 429 응답의 Retry-After 헤더 값. 없으면 null

    public FetchException(FetchError error, String message) {
        this(error, message, null, null);
    }

    public FetchException(FetchError error, String message, String retryAfter, Throwable cause) {
        super(message, cause);
        this.error = error;
        this.retryAfter = retryAfter;
    }

    public FetchError getError() {
        return error;
    }

    public String getRetryAfter() {
        return retryAfter;
    }
}
