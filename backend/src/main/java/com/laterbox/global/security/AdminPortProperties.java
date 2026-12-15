package com.laterbox.global.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * 관리 포트 설정 (PRD SEC-06, SEC-03, docs/API.md 4장).
 */
@ConfigurationProperties(prefix = "laterbox.admin-port")
public record AdminPortProperties(
        int port,                     // 관리 포트 번호. 0이면 빈 번호를 아무거나 쓴다(테스트)
        Duration sessionTimeout,      // 관리 포트 세션의 유지 시간(마지막 사용 뒤)
        List<String> allowedOrigins   // 관리 포트에서 변경 요청을 받아 줄 출처(Tailscale Serve 주소)
) {
}
