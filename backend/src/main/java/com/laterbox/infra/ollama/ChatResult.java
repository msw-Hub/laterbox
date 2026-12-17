package com.laterbox.infra.ollama;

import java.time.Duration;

/** 모델의 답과 측정값. content의 검증은 부르는 쪽이 한다(Task 066). */
public record ChatResult(
        String content,      // 모델이 쓴 답(JSON 글자)
        String doneReason,   // stop, 또는 출력 상한에 걸린 length
        int promptEvalCount, // 입력 토큰 수
        int evalCount,       // 출력 토큰 수
        Duration elapsed     // 요청을 보내고 답을 받기까지 걸린 시간
) {
}
