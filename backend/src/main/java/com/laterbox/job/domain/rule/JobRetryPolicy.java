package com.laterbox.job.domain.rule;

import java.time.Duration;

/**
 * 재시도 간격과 최종 실패 판정(PRD 4.3, 4.6). 실패 처리(Task 039)와 lease 만료 복구(Task 040)가 같이 쓴다.
 */
public final class JobRetryPolicy {

    public static final int DEFAULT_MAX_ATTEMPTS = 4; // 최초 1 + 재시도 3

    private static final Duration[] RETRY_DELAYS = { // n번째 시도가 실패한 뒤 기다리는 시간
            Duration.ofMinutes(1),
            Duration.ofMinutes(10),
            Duration.ofHours(1)
    };

    private JobRetryPolicy() {
    }

    /**
     * 그 오류 유형의 최대 시도 횟수. 지금은 모두 4회다.
     * 유형별 횟수(즉시 실패 1회, MODEL_INVALID_OUTPUT 2회)는 Task 058에서 여기에 넣는다.
     */
    public static int maxAttempts(String errorType) {
        return DEFAULT_MAX_ATTEMPTS;
    }

    /** 이번까지의 시도 횟수로 더 시도하지 않고 끝낼지 정한다. 시도 횟수는 가져갈 때 이미 올라 있다. */
    public static boolean isFinal(int attemptCount, int maxAttempts) {
        return attemptCount >= maxAttempts;
    }

    /** attemptCount번째 시도가 실패한 뒤 다음 시도까지 기다릴 시간. 1분 → 10분 → 1시간. */
    public static Duration retryDelay(int attemptCount) {
        int index = Math.min(Math.max(attemptCount, 1), RETRY_DELAYS.length) - 1;
        return RETRY_DELAYS[index];
    }
}
