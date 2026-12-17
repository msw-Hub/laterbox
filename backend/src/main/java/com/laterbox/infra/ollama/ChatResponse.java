package com.laterbox.infra.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Ollama {@code /api/chat} 응답에서 쓰는 값만 받는다. 시간 값의 단위는 나노초다. */
record ChatResponse(
        ChatMessage message,
        @JsonProperty("done_reason") String doneReason,            // stop, 또는 출력 상한에 걸린 length
        @JsonProperty("prompt_eval_count") Integer promptEvalCount, // 입력 토큰 수
        @JsonProperty("eval_count") Integer evalCount,              // 출력 토큰 수
        @JsonProperty("total_duration") Long totalDuration
) {
}
