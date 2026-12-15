package com.laterbox.user.dto.response;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserStatus;

/**
 * 회원가입 신청 결과. 항상 승인 대기(PENDING)다.
 */
public record SignupResponse(String username, UserStatus status) {

    public static SignupResponse from(User user) {
        return new SignupResponse(user.getUsername(), user.getStatus());
    }
}
