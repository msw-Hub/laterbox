package com.laterbox.infra.http;

/**
 * 외부 URL 수집이 실패한 이유. 이름은 PRD 4.6의 error_type과 같아서 작업 처리기가 그대로 기록한다.
 */
public enum FetchError {
    INVALID_URL,              // 형식 위반, 리다이렉트 Location 없음, 최대 횟수 초과 (즉시 실패)
    SSRF_BLOCKED,             // 내부 주소로 가려 함 (즉시 실패)
    UNSUPPORTED_CONTENT_TYPE, // HTML이 아닌 응답 (즉시 실패, Task 051)
    RESPONSE_TOO_LARGE,       // 압축을 푼 본문이 한도 초과 (즉시 실패, Task 051)
    HTTP_4XX,                 // 408·429를 뺀 4xx, 그 밖의 처리할 수 없는 상태 코드 (즉시 실패)
    HTTP_408,                 // 재시도
    HTTP_429,                 // 재시도, Retry-After 존중
    HTTP_5XX,                 // 재시도
    NETWORK_ERROR             // 연결 실패, DNS 조회 실패, 마감 시간 초과 (재시도)
}
