package com.laterbox.global.error;

import java.util.List;

/**
 * 입력칸을 짚어 줄 수 있는 업무 오류. 응답에 fieldErrors를 함께 담는다(docs/API.md 1.3).
 * 예: 아이디 중복(409 USERNAME_ALREADY_EXISTS)에 username 칸 문구를 붙인다.
 */
public class FieldBusinessException extends BusinessException {

    private final List<FieldErrorDetail> fieldErrors; // 응답의 fieldErrors

    public FieldBusinessException(ErrorCode errorCode, String logMessage, FieldErrorDetail... fieldErrors) {
        super(errorCode, logMessage);
        this.fieldErrors = List.of(fieldErrors);
    }

    public List<FieldErrorDetail> getFieldErrors() {
        return fieldErrors;
    }
}
