package com.laterbox.job.dto;

import com.laterbox.job.domain.enums.JobType;

import java.util.UUID;

/**
 * 점유 시간이 지난 실행 중 작업(lease 만료 복구 대상, PRD 4.3).
 */
public record ExpiredJob(
        Long id,
        Long articleId,
        JobType jobType,
        UUID lockToken,       // 만료된 실행의 번호표. 복구 갱신의 조건으로 쓴다
        int attemptCount,
        boolean articleDeleted
) {
}
