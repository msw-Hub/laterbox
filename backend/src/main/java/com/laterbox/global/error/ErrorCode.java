package com.laterbox.global.error;

import org.springframework.http.HttpStatus;

/**
 * 오류 응답의 {@code errorCode} 전체 목록. docs/API.md 6장과 이름·HTTP 상태가 같아야 한다.
 * message는 응답 {@code detail}에 그대로 나가는 고정 한국어 문구다. 예외에 담긴 자세한 이유는 응답에 쓰지 않는다.
 */
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    // 기본 400이다. 415·406처럼 프레임워크가 정한 4xx는 상태를 그대로 두고 이 코드만 쓴다
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청을 처리할 수 없습니다."),
    INVALID_URL(HttpStatus.BAD_REQUEST, "올바르지 않거나 허용되지 않는 주소입니다."),
    MEMBER_NOT_MANAGEABLE(HttpStatus.BAD_REQUEST, "관리할 수 없는 계정입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 맞지 않습니다."),
    ACCOUNT_PENDING(HttpStatus.FORBIDDEN, "관리자 승인을 기다리는 계정입니다."),
    ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN, "이용이 중지된 계정입니다."),
    DEMO_READ_ONLY(HttpStatus.FORBIDDEN, "데모 계정은 읽기 전용이므로 저장·읽음 변경·삭제는 할 수 없습니다."),
    ADMIN_REQUIRED(HttpStatus.FORBIDDEN, "관리자만 접근할 수 있습니다."),
    CSRF_INVALID(HttpStatus.FORBIDDEN, "요청을 확인할 수 없습니다. 페이지를 새로 고친 뒤 다시 시도해 주세요."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
    ARTICLE_NOT_FOUND(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."),
    MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    USERNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
    INVALID_MEMBER_STATUS(HttpStatus.CONFLICT, "현재 계정 상태에서는 처리할 수 없습니다."),
    ARTICLE_NOT_SUMMARIZABLE(HttpStatus.CONFLICT, "본문 수집이 끝나지 않았거나 실패한 글은 요약할 수 없습니다."),
    ARTICLE_CONTENT_LOCKED(HttpStatus.CONFLICT, "해당 글은 수집 또는 AI 작업 중에 있어 수정이 불가능합니다."),
    LOGIN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요."),
    SIGNUP_TEMPORARILY_UNAVAILABLE(HttpStatus.TOO_MANY_REQUESTS, "지금은 가입 신청을 받을 수 없습니다. 잠시 후 다시 시도해 주세요."),
    DAILY_SAVE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "오늘 저장할 수 있는 개수를 모두 사용했습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status; // 응답 HTTP 상태
    private final String message; // 응답 detail에 나가는 고정 한국어 문구

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}
