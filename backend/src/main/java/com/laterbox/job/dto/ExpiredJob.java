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
        String runMode,       // AUTO, MANUAL. 재시도 시각에 일괄 처리 시간대를 적용할지 가른다
        boolean articleDeleted
) {
}
