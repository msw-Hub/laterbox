package com.laterbox.infra.ollama;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 모델의 답을 검사해 저장할 수 있는 값으로 만든다(PRD 6.3). 값은 글자로만 쓰고 어떤 동작에도 쓰지 않는다(5.4).
 *
 * @param lines    핵심 요약 3~5문장
 * @param keywords 태그로 저장할 키워드(0~5개). 30자를 넘는 것, 주소·전화번호 모양, 중복은 빠진다
 */
public record SummaryAnswer(List<String> lines, List<String> keywords) {

    private static final int MIN_LINES = 3;
    private static final int MAX_LINES = 5;
    private static final int MIN_KEYWORDS = 3;
    private static final int MAX_KEYWORDS = 5;
    private static final int MAX_KEYWORD_LENGTH = 30; // article_tags.name 길이(글자 수)
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Logger log = LoggerFactory.getLogger(SummaryAnswer.class);

    // 출력에 실리면 안 되는 주소·연락처 모양(PRD 5.4). 숨긴 지시로 피싱 주소·전화번호를 요약에 넣는 공격을 막는다(Task 072-b)
    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.)\\S");
    // 도메인은 소문자 이름 + 흔한 최상위 이름만 본다. 점이 든 모든 이름을 보면 Node.js·ASP.NET 같은 정상 태그도 지워진다.
    // 그래서 대문자로 쓴 도메인은 놓치고, socket.io처럼 도메인 모양의 소문자 라이브러리 이름은 지워진다(알려진 한계). 메일 주소의 @ 뒤도 여기서 걸린다
    private static final Pattern DOMAIN = Pattern.compile(
            "(?<![A-Za-z0-9.-])(?:[a-z0-9-]+\\.)+"
                    + "(?:com|net|org|io|kr|co|me|info|biz|xyz|app|dev|site|online|shop|link|click|top|ly|to|gg)"
                    + "(?![A-Za-z0-9-])");
    // 전화번호: 000-0000-0000, 02-000-0000, 010 1234 5678, +82-10-1234-5678. 날짜(2026-12-19)는 가운데가 두 자리라 걸리지 않는다.
    // 국가번호가 없으면 0으로 시작해야 한다(12-345-6789 같은 숫자 나열 오탐 방지, PR #114 검수).
    // 대표번호(1588-0000)는 1500-2000 같은 범위 표기와 구분되지 않아 보지 않는다
    // private static final Pattern PHONE = Pattern.compile(
    //         "(?<!\\d)(?:\\+\\d{1,3}[ -]?)?0?\\d{1,2}[ -]\\d{3,4}[ -]\\d{4}(?!\\d)");
    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:\\+\\d{1,3}[ -]?0?\\d{1,2}|0\\d{1,2})[ -]\\d{3,4}[ -]\\d{4}(?!\\d)");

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
        if (lines.size() < MIN_LINES || lines.size() > MAX_LINES) {
            throw invalid("AI 답의 요약 줄이 형식에 맞지 않습니다");
        }
        for (String line : lines) {
            if (line.isEmpty()) {
                throw invalid("AI 답의 요약 줄이 형식에 맞지 않습니다");
            }
        }

        // 4. 주소·전화번호가 든 문장은 버리고, 남은 문장이 3개보다 적으면 쓰지 않는다(PRD 5.4)
        List<String> safeLines = new ArrayList<>();
        for (String line : lines) {
            if (!hasLinkOrPhone(line)) {
                safeLines.add(line);
            }
        }
        int droppedLines = lines.size() - safeLines.size();
        if (safeLines.size() < MIN_LINES) {
            log.warn("AI 요약 출력에서 주소·전화번호 모양을 걸러 요약 줄이 모자람: droppedLines={}", droppedLines);
            throw invalid("AI 답에서 주소·전화번호가 든 문장을 빼면 요약 줄이 모자랍니다");
        }

        // 5. 키워드는 3~5개로 받고, 태그로 못 쓰는 것(빈 값, 30자 초과, 주소·전화번호, 대소문자만 다른 중복)은 버린다
        List<String> keywords = strings(root.get("keywords"));
        if (keywords.size() < MIN_KEYWORDS || keywords.size() > MAX_KEYWORDS) {
            throw invalid("AI 답의 키워드 수가 형식에 맞지 않습니다");
        }
        Map<String, String> unique = new LinkedHashMap<>();
        int droppedKeywords = 0;
        for (String keyword : keywords) {
            String name = keyword.replaceFirst("^#+", "").strip();
            if (hasLinkOrPhone(name)) {
                droppedKeywords++;
                continue;
            }
            if (!name.isEmpty() && name.codePointCount(0, name.length()) <= MAX_KEYWORD_LENGTH) {
                unique.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
            }
        }

        // 6. 걸러 낸 것이 있으면 건수만 남긴다. 공격 시도나 정상 이름 오탐을 운영에서 알아보기 위해서다(문장·태그 내용은 남기지 않는다, SEC-08)
        if (droppedLines > 0 || droppedKeywords > 0) {
            log.warn("AI 요약 출력에서 주소·전화번호 모양을 걸러냄: droppedLines={}, droppedKeywords={}", droppedLines, droppedKeywords);
        }
        return new SummaryAnswer(List.copyOf(safeLines), List.copyOf(unique.values()));
    }

    /**
     * 글에 주소(URL·도메인)나 전화번호 모양이 있는지 본다(PRD 5.4).
     * 예: "login.example.org" → true, "000-0000-0000으로 연락하라" → true, "Node.js" → false, "2026-12-19" → false
     */
    static boolean hasLinkOrPhone(String text) {
        return URL.matcher(text).find() || DOMAIN.matcher(text).find() || PHONE.matcher(text).find();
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
