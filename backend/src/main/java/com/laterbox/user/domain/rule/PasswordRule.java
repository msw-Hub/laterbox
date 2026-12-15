package com.laterbox.user.domain.rule;

import java.nio.charset.StandardCharsets;

/**
 * 비밀번호 규칙. BCrypt는 앞 72바이트만 쓰므로 그보다 긴 비밀번호는 잘라 쓰지 않고 거절한다(PRD SEC-01).
 * 예: 영문 72자 → 허용, 영문 73자 → 거절, 한글 24자(72바이트) → 허용, 한글 25자(75바이트) → 거절
 */
public final class PasswordRule {

    public static final int MAX_BYTES = 72; // BCrypt가 쓰는 최대 길이 (UTF-8 바이트)

    private PasswordRule() {
    }

    /**
     * BCrypt가 잘라 쓰지 않고 그대로 쓸 수 있는 길이인지 본다.
     */
    public static boolean fitsBcrypt(String rawPassword) {
        return rawPassword.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }
}
