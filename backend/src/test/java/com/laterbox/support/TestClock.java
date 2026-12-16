package com.laterbox.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * 테스트에서 시각을 앞으로 옮길 수 있는 시계. 기다리지 않고 시간이 지난 뒤를 확인한다(testing.md 4절).
 */
public class TestClock extends Clock {

    private Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS); // PostgreSQL이 마이크로초까지만 저장하므로 맞춘다
    private final ZoneId zone = ZoneId.of("Asia/Seoul");

    /** 시각을 앞으로 옮긴다. */
    public synchronized void advance(Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public synchronized Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException("테스트 시계는 시간대를 바꾸지 않는다");
    }
}
