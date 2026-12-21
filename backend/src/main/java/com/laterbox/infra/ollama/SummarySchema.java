package com.laterbox.infra.ollama;

import java.util.List;
import java.util.Map;

/**
 * 요약 답의 모양(PRD 6.3): 핵심 3~5문장(lines)과 키워드 3~5개(keywords).
 * 모델이 어겨도 되돌릴 수 있게, 받은 답은 따로 다시 검증한다(Task 066).
 * 키워드 길이(30자)는 여기서 제한하지 않는다. 형식으로 막으면 모델이 긴 이름을 30자에서 잘라 내고,
 * 잘린 태그가 그대로 저장되기 때문이다(Task 072에서 확인). 30자 초과는 SummaryAnswer가 버린다(PRD 6.3).
 */
public final class SummarySchema {

    public static final Map<String, Object> SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "lines", Map.of(
                            "type", "array",
                            "items", Map.of("type", "string"),
                            "minItems", 3,
                            "maxItems", 5),
                    "keywords", Map.of(
                            "type", "array",
                            // "items", Map.of("type", "string", "maxLength", 30),
                            "items", Map.of("type", "string"),
                            "minItems", 3,
                            "maxItems", 5)),
            "required", List.of("lines", "keywords"));

    private SummarySchema() {
    }
}
