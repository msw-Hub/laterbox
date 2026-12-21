package com.laterbox.job.domain.rule;

import com.laterbox.job.domain.enums.JobType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 일괄 처리 시간대 판단(PRD 4.3, Task 068). 막는 사고:
 * 요약이 낮에 돌거나 밤에 돌지 않는 것(경계·시간대 착오), 재시도가 지난 시각이나 하루 늦은 시각으로 미뤄지는 것.
 */
class BatchWindowTest {

    private final BatchWindow window = new BatchWindow(LocalTime.of(1, 0), LocalTime.of(7, 0));

    @ParameterizedTest
    @CsvSource({
            "2026-12-18T00:59:59+09:00, false",
            "2026-12-18T01:00:00+09:00, true",
            "2026-12-18T06:59:59+09:00, true",
            "2026-12-18T07:00:00+09:00, false"
    })
    void 시작_시각은_안이고_끝_시각은_밖이다(String at, boolean expected) {
        assertThat(window.contains(instant(at))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-18T00:30:00+09:00, 2026-12-18T01:00:00+09:00", // 시작 전 → 그날
            "2026-12-18T03:00:00+09:00, 2026-12-18T03:00:00+09:00", // 안 → 그대로
            "2026-12-18T07:00:00+09:00, 2026-12-19T01:00:00+09:00", // 끝 → 다음 날
            "2026-12-31T23:00:00+09:00, 2027-01-01T01:00:00+09:00"  // 해를 넘김
    })
    void 시간대_밖의_시각은_다음_시작_시각으로_미룬다(String at, String expected) {
        assertThat(window.deferToWindow(instant(at))).isEqualTo(instant(expected));
    }

    @ParameterizedTest
    @CsvSource({
            "SUMMARIZE, AUTO,   2026-12-19T01:00:00+09:00",
            "SUMMARIZE, MANUAL, 2026-12-18T12:00:00+09:00",
            "EXTRACT,   AUTO,   2026-12-18T12:00:00+09:00"
    })
    void 재시도_시각은_자동_요약만_미룬다(JobType jobType, String runMode, String expected) {
        Instant noon = instant("2026-12-18T12:00:00+09:00");

        assertThat(window.adjustRetryAt(jobType, runMode, noon)).isEqualTo(instant(expected));
    }

    @Test
    void 시작이_끝보다_늦거나_같거나_비어_있으면_만들_수_없다() {
        assertThatThrownBy(() -> new BatchWindow(LocalTime.of(23, 0), LocalTime.of(5, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BatchWindow(LocalTime.of(1, 0), LocalTime.of(1, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BatchWindow(null, LocalTime.of(7, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BatchWindow(LocalTime.of(1, 0), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Instant instant(String text) {
        return OffsetDateTime.parse(text).toInstant();
    }
}
