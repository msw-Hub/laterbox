package com.laterbox.infra.ollama;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 모델의 답을 검사해 저장할 수 있는 값으로 만든다(PRD 6.3). 값은 글자로만 쓰고 어떤 동작에도 쓰지 않는다(5.4).
 *
 * @param lines    핵심 요약 3~5문장
 * @param keywords 태그로 저장할 키워드(0~5개). 30자를 넘는 것과 중복은 빠진다
 */
public record SummaryAnswer(List<String> lines, List<String> keywords) {

    private static final int MIN_LINES = 3;
    private static final int MAX_LINES = 5;
    private static final int MIN_KEYWORDS = 3;
    private static final int MAX_KEYWORDS = 5;
    private static final int MAX_KEYWORD_LENGTH = 30; // article_tags.name 길이(글자 수)
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** 답이 정한 모양이 아니면 MODEL_INVALID_OUTPUT으로 던진다. 메시지에 답 내용은 넣지 않는다(SEC-08). */
    public static SummaryAnswer parse(ChatResult result) {
        // 1. 출력 상한에 걸려 잘린 답은 쓰지 않는다
        if ("length".equals(result.doneReason())) {
            throw invalid("AI 답이 출력 상한에서 잘렸습니다");
        }

        // 2. JSON으로 읽는다
        JsonNode root;
        try {
            root = MAPPER.readTree(result.content());
        } catch (JacksonException e) {
            throw invalid("AI 답이 JSON이 아닙니다");
        }

        // 3. 요약 문장은 3~5개이고 모두 글자가 있어야 한다
        List<String> lines = strings(root.get("lines"));
        if (lines.size() < MIN_LINES || lines.size() > MAX_LINES || lines.stream().anyMatch(String::isEmpty)) {
            throw invalid("AI 답의 요약 줄이 형식에 맞지 않습니다");
        }

        // 4. 키워드는 3~5개로 받고, 태그로 못 쓰는 것(빈 값, 30자 초과, 대소문자만 다른 중복)은 버린다
        List<String> keywords = strings(root.get("keywords"));
        if (keywords.size() < MIN_KEYWORDS || keywords.size() > MAX_KEYWORDS) {
            throw invalid("AI 답의 키워드 수가 형식에 맞지 않습니다");
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String keyword : keywords) {
            String name = keyword.replaceFirst("^#+", "").strip();
            if (!name.isEmpty() && name.codePointCount(0, name.length()) <= MAX_KEYWORD_LENGTH) {
                unique.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return new SummaryAnswer(lines, List.copyOf(unique.values()));
    }

    // 글자 배열을 읽는다. 배열이 아니거나 글자가 아닌 값이 섞이면 형식 위반이다
    private static List<String> strings(JsonNode array) {
        if (array == null || !array.isArray()) {
            throw invalid("AI 답에 필요한 목록이 없습니다");
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isString()) {
                throw invalid("AI 답의 목록에 글자가 아닌 값이 있습니다");
            }
            values.add(clean(item.stringValue()));
        }
        return values;
    }

    // 줄바꿈·연속 공백은 빈칸 하나로 줄이고, 보이지 않는 문자(제어 문자, 폭 없는 공백, 짝 없는 서로게이트)는 지운다.
    // PostgreSQL은 NUL 문자를 저장하지 못하고, 보이지 않는 글자만 있는 줄은 빈 줄과 같기 때문이다
    private static String clean(String value) {
        return InvisibleChars.remove(value).replaceAll("(?U)\\s+", " ").strip();
    }

    private static OllamaException invalid(String message) {
        return new OllamaException(OllamaError.MODEL_INVALID_OUTPUT, message);
    }
}
