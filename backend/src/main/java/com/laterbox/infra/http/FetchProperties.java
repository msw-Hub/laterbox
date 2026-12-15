package com.laterbox.infra.http;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 외부 URL 수집 제한값(PRD 5.2 SSRF-08·09). 테스트는 짧은 값으로 객체를 직접 만들어 넘긴다.
 */
@ConfigurationProperties(prefix = "laterbox.fetch")
public record FetchProperties(
        Duration totalTimeout, // 리다이렉트를 포함한 요청 하나의 전체 마감 시간(15초)
        int maxRedirects,      // 따라갈 리다이렉트 최대 횟수(3회)
        long maxBodyBytes      // 압축을 푼 본문 최대 바이트(5MB, Task 051)
) {
}
