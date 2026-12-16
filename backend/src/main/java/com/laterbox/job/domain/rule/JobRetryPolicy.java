package com.laterbox.job.domain.rule;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;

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

    private static final Set<String> IMMEDIATE_FAIL_TYPES = Set.of( // 영구 오류: 1회로 끝
            "INVALID_URL", "SSRF_BLOCKED", "UNSUPPORTED_CONTENT_TYPE", "RESPONSE_TOO_LARGE",
            "HTTP_4XX", "PARSE_FAILED", "EMPTY_CONTENT");

    private static final Set<String> RETRYABLE_TYPES = Set.of( // 일시 오류: 기본 4회
            "HTTP_429", "HTTP_5XX", "HTTP_408", "NETWORK_ERROR", "MODEL_TIMEOUT", "MODEL_ERROR");

    private static final int MODEL_INVALID_OUTPUT_MAX_ATTEMPTS = 2; // 1회만 재시도

    private static final Duration MAX_RETRY_AFTER = Duration.ofHours(1); // Retry-After 반영분의 상한

    /**
     * 그 오류 유형의 최대 시도 횟수(PRD 4.6). 즉시 실패 유형 1회, MODEL_INVALID_OUTPUT 2회, 재시도 유형 4회.
     * 모르는 유형은 4회로 본다: 몇 번 더 시도할 뿐 끝없이 돌지 않고, 이름 오타로 작업이 첫 실패에 버려지지도 않는다.
     */
    public static int maxAttempts(String errorType) {
        // Set.of(...)는 null을 넣어 물으면 예외를 던지므로 먼저 거른다
        if (errorType == null) {
            return DEFAULT_MAX_ATTEMPTS;
        }
        if (IMMEDIATE_FAIL_TYPES.contains(errorType)) {
            return 1;
        }
        if ("MODEL_INVALID_OUTPUT".equals(errorType)) {
            return MODEL_INVALID_OUTPUT_MAX_ATTEMPTS;
        }
        return DEFAULT_MAX_ATTEMPTS;
    }

    /** PRD 4.6 표에 있는 오류 유형인지. 모르는 유형이면 호출한 쪽이 경고 로그를 남긴다. */
    public static boolean isKnownType(String errorType) {
        if (errorType == null) {
            return false;
        }
        return IMMEDIATE_FAIL_TYPES.contains(errorType) || RETRYABLE_TYPES.contains(errorType)
                || "MODEL_INVALID_OUTPUT".equals(errorType) || "CANCELLED_BY_DELETE".equals(errorType);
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

    /**
     * 다음 시도 시각을 정한다. 기본 간격이 원칙이고, HTTP_429의 Retry-After가 더 길면 그 값을 쓴다(최대 1시간).
     */
    public static Instant nextRetryAt(int attemptCount, String errorType, String retryAfter, Instant now) {
        // 1. 기본 간격
        Duration delay = retryDelay(attemptCount);

        // 2. 429만 Retry-After를 읽는다. 읽을 수 없으면 기본 간격 그대로다
        if ("HTTP_429".equals(errorType)) {
            Duration requested = parseRetryAfter(retryAfter, now);
            // 3. 기본 간격보다 길 때만 반영하되 1시간을 넘기지 않는다
            if (requested != null && requested.compareTo(delay) > 0) {
                if (requested.compareTo(MAX_RETRY_AFTER) > 0) {
                    delay = MAX_RETRY_AFTER;
                } else {
                    delay = requested;
                }
            }
        }
        return now.plus(delay);
    }

    /**
     * Retry-After 값(초 정수 또는 HTTP 날짜 RFC 1123)을 기다릴 시간으로 바꾼다.
     * 비었거나 읽을 수 없거나 이미 지난 시각이면 null이다.
     */
    static Duration parseRetryAfter(String value, Instant now) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();

        // 1. 숫자만 있으면 초 단위다("-5" 같은 음수는 숫자만이 아니므로 여기서 걸러진다). 너무 큰 수는 상한과 같다
        if (text.matches("\\d+")) {
            try {
                return Duration.ofSeconds(Long.parseLong(text));
            } catch (NumberFormatException e) {
                return MAX_RETRY_AFTER;
            }
        }

        // 2. 아니면 HTTP 날짜로 읽는다. 지금보다 앞이면 쓰지 않는다
        try {
            Instant at = ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            Duration wait = Duration.between(now, at);
            if (wait.isNegative()) {
                return null;
            }
            return wait;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
