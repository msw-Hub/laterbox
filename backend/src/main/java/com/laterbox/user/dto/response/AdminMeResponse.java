package com.laterbox.user.dto.response;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;

/**
 * 관리 포트 로그인 응답 (docs/API.md 18). 저장 한도는 공개 포트의 일이라 넣지 않는다.
 */
public record AdminMeResponse(
        Long id,
        String username,
        String name,
        UserRole role // 항상 ADMIN
) {

    public static AdminMeResponse from(User user) {
        return new AdminMeResponse(user.getId(), user.getUsername(), user.getName(), user.getRole());
    }
}
