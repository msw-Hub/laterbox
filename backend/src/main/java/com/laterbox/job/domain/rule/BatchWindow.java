package com.laterbox.job.domain.rule;

import com.laterbox.job.domain.enums.JobType;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * AI 요약의 일괄 처리 시간대(PRD 4.3, Task 068). 시작 시각은 포함하고 끝 시각은 포함하지 않는다. 시간대는 Asia/Seoul 고정이다.
 * 예: 01:00~07:00이면 01:00:00은 안, 07:00:00은 밖이다.
 */
public class BatchWindow {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final LocalTime start; // 시작 시각(포함)
    private final LocalTime end;   // 끝 시각(미포함)

    /**
     * 시작이 끝보다 앞서야 한다. 자정을 넘는 시간대(예: 23:00~05:00)는 지원하지 않아 서버가 뜨지 않는다.
     */
    public BatchWindow(LocalTime start, LocalTime end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("일괄 처리 시간대의 시작과 끝이 모두 있어야 한다: start=" + start + ", end=" + end);
        }
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException(
                    "일괄 처리 시간대의 시작은 끝보다 앞서야 한다(자정을 넘는 시간대는 지원하지 않는다): start=" + start + ", end=" + end);
        }
        this.start = start;
        this.end = end;
    }

    /** 그 시각이 시간대 안인지 본다. */
    public boolean contains(Instant instant) {
        LocalTime time = instant.atZone(ZONE).toLocalTime();
        return !time.isBefore(start) && time.isBefore(end);
    }

    /**
     * 시간대 안이면 그대로, 밖이면 다음에 오는 시작 시각을 돌려준다.
     * 예(01:00~07:00): 00:30 → 그날 01:00, 07:00 → 다음 날 01:00.
     */
    public Instant deferToWindow(Instant instant) {
        // 1. 시간대 안이면 미룰 것이 없다
        if (contains(instant)) {
            return instant;
        }
        // 2. 오늘 시작 전이면 오늘 시작 시각이다
        ZonedDateTime dateTime = instant.atZone(ZONE);
        if (dateTime.toLocalTime().isBefore(start)) {
            return dateTime.toLocalDate().atTime(start).atZone(ZONE).toInstant();
        }
        // 3. 오늘 시간대가 끝났으면 다음 날 시작 시각이다
        return dateTime.toLocalDate().plusDays(1).atTime(start).atZone(ZONE).toInstant();
    }

    /**
     * 실패나 만료 복구로 정한 재시도 시각에 시간대 규칙을 적용한다(PRD 4.3).
     * 자동 실행 요약만 다음 시간대로 미룬다. 수동 실행(MANUAL)과 본문 수집은 시간대 제한이 없어 그대로다.
     */
    public Instant adjustRetryAt(JobType jobType, String runMode, Instant retryAt) {
        if (jobType == JobType.SUMMARIZE && "AUTO".equals(runMode)) {
            return deferToWindow(retryAt);
        }
        return retryAt;
    }
}
