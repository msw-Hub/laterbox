package com.laterbox.global.config;

import com.laterbox.job.domain.rule.BatchWindow;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 설정값으로 일괄 처리 시간대 규칙을 만든다. 시작이 끝보다 늦거나 같으면 여기서 기동이 실패한다.
 */
@Configuration
@EnableConfigurationProperties(BatchWindowProperties.class)
public class BatchWindowConfig {

    @Bean
    public BatchWindow batchWindow(BatchWindowProperties properties) {
        return new BatchWindow(properties.start(), properties.end());
    }
}
