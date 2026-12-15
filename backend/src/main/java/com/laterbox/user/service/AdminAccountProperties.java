package com.laterbox.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 관리자 계정 설정값. 관리자는 가입으로 만들 수 없고 이 값으로만 만든다(PRD FR-01).
 */
@ConfigurationProperties(prefix = "laterbox.admin")
public record AdminAccountProperties(
        String username, // 아이디
        String password, // 처음 만들 때만 쓰는 비밀번호
        String name      // 이름
) {

    /**
     * 세 값이 모두 채워졌는지 본다.
     */
    public boolean isConfigured() {
        return hasText(username) && hasText(password) && hasText(name);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
