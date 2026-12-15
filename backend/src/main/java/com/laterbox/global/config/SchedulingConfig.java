package com.laterbox.global.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 정해진 시각에 도는 작업을 켠다. 테스트에서는 끄고 필요한 메서드를 직접 부른다(testing.md 4절).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "laterbox.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
