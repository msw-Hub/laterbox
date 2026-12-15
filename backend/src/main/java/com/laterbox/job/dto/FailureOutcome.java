package com.laterbox.job.dto;

/**
 * 실패 처리의 결과(PRD 4.3, 4.4).
 */
public enum FailureOutcome {
    RETRY_SCHEDULED,   // 대기로 돌리고 재시도 시각을 정했다
    FAILED,            // 최대 시도 횟수에 닿아 최종 실패로 끝냈다
    CANCELLED_DELETED, // 글이 삭제돼 재시도하지 않고 취소했다
    STALE              // 이 실행의 번호표가 더는 유효하지 않아 아무것도 바꾸지 않았다
}
