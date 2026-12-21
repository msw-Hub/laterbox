package com.laterbox.job.domain.enums;

import java.time.Duration;

/**
 * 작업 종류와 점유 시간(lease, PRD 4.3). lease는 고정값이고 실행 중 연장하지 않는다.
 */
public enum JobType {
    EXTRACT(Duration.ofMinutes(2)),   // 본문 수집
    SUMMARIZE(Duration.ofMinutes(30)); // AI 요약. AI 호출 제한 20분보다 길게 잡는다

    private final Duration lease; // 가져간 뒤 이 시간이 지나면 만료 복구 대상이 된다

    JobType(Duration lease) {
        this.lease = lease;
    }

    public Duration getLease() {
        return lease;
    }
}
