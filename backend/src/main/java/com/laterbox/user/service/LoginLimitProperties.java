package com.laterbox.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 로그인 실패 제한 설정값 (PRD SEC-02, 기본값은 결정 2026-12-13).
 */
@ConfigurationProperties(prefix = "laterbox.login-limit")
public record LoginLimitProperties(
        int accountMaxFailures, // 계정당 허용 실패 횟수. 이 횟수에 닿으면 막는다
        int ipMaxFailures,      // IP당 허용 실패 횟수
        Duration window,        // 실패를 세는 시간
        Duration block,         // 막는 시간
        Duration retention      // 세는 시간과 차단이 모두 끝난 뒤 기록을 남겨 두는 시간 (PRD 6.4)
) {
}
