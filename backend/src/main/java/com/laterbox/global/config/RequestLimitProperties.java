package com.laterbox.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 요청 크기 상한(docs/API.md 22번).
 */
@ConfigurationProperties(prefix = "laterbox.request-limit")
public record RequestLimitProperties(
        long contentMaxBytes // 본문 직접 넣기 요청의 최대 바이트(기본 8MB)
) {
}
