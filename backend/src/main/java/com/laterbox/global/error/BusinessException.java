package com.laterbox.global.error;

/**
 * 업무 오류를 던지는 예외. {@code throw new BusinessException(ErrorCode.XXX)} 하나로 쓰고 오류마다 클래스를 만들지 않는다.
 * 응답에는 {@link ErrorCode}의 고정 문구만 나간다. 생성자에 넘기는 설명은 로그에만 남으므로 비밀 값과 본문을 넣지 않는다(SEC-08).
 * 응답에 값을 더 담아야 할 때(예: dailyLimit)만 이 클래스를 상속한다.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode; // 응답 상태와 errorCode를 정하는 값

    /** 로그용 설명 없이 만든다. 로그에는 errorCode 이름이 남는다. */
    public BusinessException(ErrorCode errorCode) {
        super(errorCode.name());
        this.errorCode = errorCode;
    }

    /** 로그에만 남을 설명을 함께 담는다. */
    public BusinessException(ErrorCode errorCode, String logMessage) {
        super(logMessage);
        this.errorCode = errorCode;
    }

    /** 로그에만 남을 설명과 원인 예외를 함께 담는다. */
    public BusinessException(ErrorCode errorCode, String logMessage, Throwable cause) {
        super(logMessage, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
