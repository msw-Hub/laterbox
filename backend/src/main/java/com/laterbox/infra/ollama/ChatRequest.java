package com.laterbox.infra.ollama;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/** Ollama {@code /api/chat} 요청 본문. */
record ChatRequest(
        String model,
        List<ChatMessage> messages,
        boolean stream,             // false면 답을 다 만든 뒤 한 번에 준다
        boolean think,              // false면 추론 모델의 생각 과정을 끈다(Task 012 측정 조건)
        Map<String, Object> format, // 답의 모양을 고정하는 JSON Schema
        Options options
) {

    record Options(
            @JsonProperty("num_ctx") int numCtx,
            @JsonProperty("num_predict") int numPredict,
            double temperature          // 낮을수록 답이 일정하고 덜 지어낸다(2026-12-18 실험, TROUBLESHOOTING-SUMMARY-QUALITY.md)
    ) {
    }
}
