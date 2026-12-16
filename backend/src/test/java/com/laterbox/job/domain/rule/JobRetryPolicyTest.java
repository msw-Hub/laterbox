package com.laterbox.job.domain.rule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 오류 유형별 최대 시도 횟수와 Retry-After 반영(PRD 4.6, Task 058). 막는 사고:
 * 영구 오류를 4번 다시 시도하는 것, 모델 잘못된 출력을 끝없이 시도하는 것, 서버가 요청한 대기 시간을 무시하거나 무한정 따르는 것.
 */
class JobRetryPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");

    @ParameterizedTest
    @CsvSource({
            "INVALID_URL,1", "SSRF_BLOCKED,1", "UNSUPPORTED_CONTENT_TYPE,1", "RESPONSE_TOO_LARGE,1",
            "HTTP_4XX,1", "PARSE_FAILED,1", "EMPTY_CONTENT,1",
            "MODEL_INVALID_OUTPUT,2",
            "HTTP_429,4", "HTTP_5XX,4", "HTTP_408,4", "NETWORK_ERROR,4", "MODEL_TIMEOUT,4", "MODEL_ERROR,4",
            "UNKNOWN_TYPE,4"
    })
    void 오류_유형별_최대_시도_횟수(String errorType, int expected) {
        assertThat(JobRetryPolicy.maxAttempts(errorType)).isEqualTo(expected);
    }

    @Test
    void 모르는_유형은_알려지지_않은_것으로_구분된다() {
        assertThat(JobRetryPolicy.isKnownType("UNKNOWN_TYPE")).isFalse();
        assertThat(JobRetryPolicy.isKnownType("MODEL_ERROR")).isTrue();
        assertThat(JobRetryPolicy.isKnownType("CANCELLED_BY_DELETE")).isTrue();
        assertThat(JobRetryPolicy.isKnownType(null)).isFalse();
        assertThat(JobRetryPolicy.maxAttempts(null)).isEqualTo(4);
    }

    @Test
    void Retry_After_초가_기본_간격보다_길면_그_값을_쓴다() {
        // 1회 실패 기본 간격은 1분, 600초 요청이면 10분
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", "600", NOW)).isEqualTo(NOW.plusSeconds(600));
    }

    @Test
    void Retry_After_HTTP_날짜도_읽는다() {
        String date = "Wed, 16 Dec 2026 03:10:00 GMT"; // NOW 10분 뒤
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", date, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    void Retry_After는_최대_1시간까지만_반영한다() {
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", "86400", NOW)).isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", "99999999999999999999", NOW))
                .isEqualTo(NOW.plus(Duration.ofHours(1)));
    }

    @Test
    void Retry_After가_기본_간격보다_짧으면_기본_간격을_쓴다() {
        // 2회 실패 기본 간격은 10분
        assertThat(JobRetryPolicy.nextRetryAt(2, "HTTP_429", "5", NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @ParameterizedTest
    @CsvSource(value = {"abc", "-5", "1.5", "''", "Wed, 99 Foo 2026", "Wed, 16 Dec 2026 02:00:00 GMT"})
    void 읽을_수_없거나_음수이거나_지난_시각이면_기본_간격이다(String retryAfter) {
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", retryAfter, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
    }

    @Test
    void Retry_After가_없거나_429가_아니면_기본_간격이다() {
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_429", null, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
        assertThat(JobRetryPolicy.nextRetryAt(1, "HTTP_5XX", "600", NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
    }
}
