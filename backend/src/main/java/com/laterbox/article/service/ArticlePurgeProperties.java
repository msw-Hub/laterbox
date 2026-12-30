package com.laterbox.article.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 지운 글을 DB에서 완전히 지우는 설정(PRD 6.4, Task 114). 값이 없거나 0 이하면 기동이 실패한다.
 */
@ConfigurationProperties(prefix = "laterbox.article-purge")
public record ArticlePurgeProperties(
        Duration retention, // 글을 지운 뒤 DB에 남겨 두는 시간
        int batchSize       // 한 번에 지울 글의 최대 개수
) {

    public ArticlePurgeProperties {
        // 0 이하면 방금 지운 글까지 곧바로 사라지고 되돌릴 수 없으므로 설정 실수로 본다
        if (retention == null || retention.isZero() || retention.isNegative()) {
            throw new IllegalArgumentException("laterbox.article-purge.retention은 0보다 커야 합니다: " + retention);
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("laterbox.article-purge.batch-size는 0보다 커야 합니다: " + batchSize);
        }
    }
}
