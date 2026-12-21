package com.laterbox.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 회원가입 제한 설정값 (PRD SEC-10, 기본값은 결정 2026-12-13).
 */
@ConfigurationProperties(prefix = "laterbox.signup-limit")
public record SignupLimitProperties(
        int ipMaxRequests, // 같은 IP의 허용 신청 횟수. 이 횟수에 닿으면 다음 신청부터 막는다
        Duration window,   // 신청을 세는 시간
        Duration block,    // 막는 시간
        int maxPending,    // 승인 대기 회원이 이 수에 닿으면 신청을 받지 않는다
        Duration retention // 세는 시간과 차단이 모두 끝난 뒤 기록을 남겨 두는 시간 (PRD 6.4)
) {
}
