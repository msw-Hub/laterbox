package com.laterbox.infra.ollama;

import java.util.List;
import java.util.Map;

/**
 * 요약 답의 모양(PRD 6.3): 핵심 3줄(lines)과 키워드 3~5개(keywords).
 * 모델이 어겨도 되돌릴 수 있게, 받은 답은 따로 다시 검증한다(Task 066).
 */
public final class SummarySchema {

    public static final Map<String, Object> SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "lines", Map.of(
                            "type", "array",
                            "items", Map.of("type", "string"),
                            "minItems", 3,
                            "maxItems", 3),
                    "keywords", Map.of(
                            "type", "array",
                            "items", Map.of("type", "string", "maxLength", 30),
                            "minItems", 3,
                            "maxItems", 5)),
            "required", List.of("lines", "keywords"));

    private SummarySchema() {
    }
}
