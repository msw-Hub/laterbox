package com.laterbox.worker;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 작업 워커 설정(Task 041, 개발자 결정 2026-12-16). 워커는 종류마다 하나(수집 1, 요약 1)다.
 */
@ConfigurationProperties(prefix = "laterbox.worker")
public record WorkerProperties(
        Duration pollInterval,     // 일감이 없을 때 대기열을 다시 보는 간격
        Duration recoveryInterval  // 점유 시간이 지난 작업을 복구하는 간격
) {
}
