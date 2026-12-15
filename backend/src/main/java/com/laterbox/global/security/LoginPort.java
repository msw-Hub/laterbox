package com.laterbox.global.security;

/**
 * 세션을 만든 포트. 두 포트가 세션 저장소를 함께 쓰므로 세션에 적어 두고 관리 포트에서 검사한다(docs/TECH.md 2절 6항).
 */
public enum LoginPort {
    PUBLIC, ADMIN;

    /** 세션 속성 이름 */
    public static final String SESSION_ATTRIBUTE = "laterbox.loginPort";
}
