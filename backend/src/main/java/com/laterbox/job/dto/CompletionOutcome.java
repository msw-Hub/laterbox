package com.laterbox.job.dto;

/**
 * 결과 반영의 결과(PRD 4.3 fencing, 4.4).
 */
public enum CompletionOutcome {
    COMPLETED,         // 결과를 저장하고 작업을 끝냈다
    CANCELLED_DELETED, // 글이 삭제돼 결과를 버리고 작업을 취소했다
    STALE              // 이 실행의 번호표가 더는 유효하지 않아 아무것도 저장하지 않았다
}
