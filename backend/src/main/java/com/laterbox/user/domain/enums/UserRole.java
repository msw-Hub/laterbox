package com.laterbox.user.domain.enums;

/**
 * 계정의 역할 (PRD 2장).
 */
public enum UserRole {
    ADMIN,  // 관리자. 소유자 한 명이며 설정으로만 만든다
    MEMBER, // 가입하고 승인받은 회원
    DEMO    // 읽기 전용 데모 계정
}
