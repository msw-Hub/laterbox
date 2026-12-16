package com.laterbox.article.domain.rule;

/**
 * 제목·출처 검색어 다듬기(PRD FR-08, 6.2, docs/guides/search-scenarios.md D1~D4).
 */
public final class SearchKeyword {

    private SearchKeyword() {
    }

    /** 앞뒤 공백을 지운다. 남는 것이 없으면 검색하지 않는 것(null)으로 본다. 예: "  spring " → "spring", "   " → null */
    public static String normalize(String keyword) {
        if (keyword == null) {
            return null;
        }
        String stripped = keyword.strip();
        if (stripped.isEmpty()) {
            return null;
        }
        return stripped;
    }

    /** LIKE의 특수 글자를 글자 그대로 찾게 바꾸고 양쪽에 %를 붙인다. 예: "100%" → "%100\%%" */
    public static String toLikePattern(String keyword) {
        // 1. 역슬래시를 가장 먼저 바꿔야 뒤에서 붙이는 역슬래시가 다시 바뀌지 않는다
        String escaped = keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");

        // 2. 부분 문자열 검색이 되게 감싼다
        return "%" + escaped + "%";
    }
}
