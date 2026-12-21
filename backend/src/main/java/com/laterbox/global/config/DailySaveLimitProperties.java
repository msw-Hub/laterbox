package com.laterbox.global.config;

import com.laterbox.user.domain.enums.UserRole;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 역할별 하루 저장 한도 (PRD 6.2, docs/API.md GET /api/auth/me). 데모는 저장할 수 없어 한도가 없다.
 */
@ConfigurationProperties(prefix = "laterbox.daily-save-limit")
public record DailySaveLimitProperties(
        int admin, // 관리자 하루 저장 한도
        int member // 회원 하루 저장 한도
) {

    /**
     * 역할의 하루 저장 한도. 데모는 null이다.
     */
    public Integer limitOf(UserRole role) {
        if (role == UserRole.ADMIN) {
            return admin;
        }
        if (role == UserRole.MEMBER) {
            return member;
        }
        return null;
    }
}
