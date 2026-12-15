package com.laterbox.global.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 클라이언트 IP 판단 설정 (PRD SEC-02, ROADMAP R-08).
 */
@ConfigurationProperties(prefix = "laterbox.security.client-ip")
public record ClientIpProperties(
        List<String> trustedProxies // CF-Connecting-IP를 믿을 출발지 주소(cloudflared 컨테이너). 비어 있으면 믿지 않는다
) {
}
