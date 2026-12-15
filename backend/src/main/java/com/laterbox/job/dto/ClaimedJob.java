package com.laterbox.job.dto;

import com.laterbox.job.domain.enums.JobType;

import java.time.Instant;
import java.util.UUID;

/**
 * 워커가 가져간 작업. 결과를 반영할 때 lockToken이 그대로인지로 자기 실행이 아직 유효한지 확인한다(fencing, Task 038).
 */
public record ClaimedJob(
        Long id,
        Long articleId,
        JobType jobType,
        UUID lockToken,      // 이번 실행의 번호표
        int attemptCount,    // 이번 실행을 포함한 시도 횟수
        Instant leaseUntil,  // 점유 만료 시각
        String runMode       // AUTO, MANUAL
) {
}
