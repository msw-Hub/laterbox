package com.laterbox.infra.ollama;

/**
 * AI 호출이 실패한 이유. 이름은 PRD 4.6의 error_type과 같아서 작업 처리기가 그대로 기록한다.
 */
public enum OllamaError {
    MODEL_TIMEOUT,       // 마감 시간 초과 (재시도, 회로 차단은 Task 069)
    MODEL_ERROR,         // 연결 실패, 오류 상태 코드 (재시도)
    MODEL_INVALID_OUTPUT // 응답을 읽을 수 없거나 답이 비었음 (1회만 재시도)
}
