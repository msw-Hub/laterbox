package com.laterbox.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalTime;

/**
 * AI 요약 일괄 처리 시간대 설정(PRD 4.3, Task 068). 값은 "01:00"처럼 ISO 시각 형식이며 Asia/Seoul 기준이다.
 */
@ConfigurationProperties(prefix = "laterbox.batch-window")
public record BatchWindowProperties(
        @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start, // 시작 시각(포함)
        @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end    // 끝 시각(미포함)
) {
}
