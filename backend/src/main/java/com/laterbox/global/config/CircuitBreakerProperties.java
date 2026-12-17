package com.laterbox.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * AI 요약 회로 차단 설정(PRD 4.5, Task 069). 값이 없거나 0 이하면 기동이 실패한다.
 */
@ConfigurationProperties(prefix = "laterbox.circuit-breaker")
public record CircuitBreakerProperties(
        Duration openDuration // 타임아웃 뒤 요약을 멈추는 시간
) {

    public CircuitBreakerProperties {
        // 0 이하면 차단이 열리자마자 닫혀 있으나 마나 하므로 설정 실수로 본다
        if (openDuration == null || openDuration.isZero() || openDuration.isNegative()) {
            throw new IllegalArgumentException("laterbox.circuit-breaker.open-duration은 0보다 커야 합니다: " + openDuration);
        }
    }
}
