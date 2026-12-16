package com.laterbox.article.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 본문 정제 설정(PRD 6.2). 테스트는 값을 직접 넣어 객체를 만든다.
 */
@ConfigurationProperties(prefix = "laterbox.content")
public record ContentProperties(
        int maxSanitizedLength // 정제한 HTML 문자열의 최대 글자 수(기본 200,000자)
) {
}
