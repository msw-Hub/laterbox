package com.laterbox.user.domain.enums;

/**
 * 계정 상태 (PRD 2장). 거절한 신청은 상태가 아니라 행을 지운다.
 */
public enum UserStatus {
    PENDING,   // 승인 대기
    APPROVED,  // 승인됨
    SUSPENDED  // 이용 중지
}
