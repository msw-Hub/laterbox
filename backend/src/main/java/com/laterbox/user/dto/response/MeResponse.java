package com.laterbox.user.dto.response;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;

/**
 * 로그인한 사용자 정보 (docs/API.md GET /api/auth/me).
 */
public record MeResponse(
        Long id,
        String username,
        String name,
        UserRole role,
        Integer dailySaveLimit // 하루 저장 한도. 데모는 null
) {

    public static MeResponse from(User user, Integer dailySaveLimit) {
        return new MeResponse(user.getId(), user.getUsername(), user.getName(), user.getRole(), dailySaveLimit);
    }
}
