package com.laterbox.global.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 변경 요청을 받아 줄 출처(Origin) 목록 (PRD SEC-04, docs/API.md 2장). 예: https://laterbox.example
 */
@ConfigurationProperties(prefix = "laterbox.security")
public record OriginProperties(
        List<String> allowedOrigins // 허용 출처. 끝에 슬래시 없이 scheme://host[:port]
) {
}
