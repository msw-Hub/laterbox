package com.laterbox.article.domain.rule;

import com.laterbox.article.domain.enums.FallbackType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 요약 전에 보여 줄 대체 요약을 고른다(PRD FR-04, Task 057). 스프링·DB 없이 입력만으로 결과가 정해진다.
 * 순서: meta description → og:description → 정제 본문의 앞 문단 3개 → 없음.
 */
public final class FallbackSummaryPicker {

    private static final int MAX_LENGTH = 500; // 대체 요약 최대 글자 수
    private static final int MAX_PARAGRAPHS = 3; // 발췌에 쓰는 문단 수

    private FallbackSummaryPicker() {
    }

    /**
     * 고른 결과. 종류가 NONE이면 summary는 null이고 안내 문구는 화면이 정한다(docs/API.md).
     *
     * @param type    대체 요약 종류
     * @param summary 일반 텍스트(HTML 태그 없음), 최대 500자
     */
    public record Result(FallbackType type, String summary) {
    }

    /**
     * 대체 요약을 고른다. 예: meta description이 "소개" → (META_DESCRIPTION, "소개"),
     * 둘 다 없고 본문이 {@code <p>가</p><p>나</p>} → (EXCERPT, "가\n나").
     *
     * @param document      수집한 문서(meta 읽기용)
     * @param sanitizedHtml 정제한 본문 HTML(발췌용). 원본 문서에서 뽑지 않아 스크립트·숨은 요소가 섞이지 않는다
     */
    public static Result pick(Document document, String sanitizedHtml) {
        // 1. meta description → og:description 순서로 유효한 값을 찾는다(R6)
        String meta = metaContent(document, "meta[name=description]");
        if (meta == null) {
            meta = metaContent(document, "meta[property=og:description]");
        }
        if (meta != null) {
            return new Result(FallbackType.META_DESCRIPTION, truncate(meta));
        }

        // 2. 없으면 정제 본문에서 글자가 있는 문단을 앞에서 3개까지 줄바꿈 하나로 이어 붙인다(R7)
        String excerpt = excerpt(sanitizedHtml);
        if (excerpt != null) {
            return new Result(FallbackType.EXCERPT, truncate(excerpt));
        }

        // 3. 둘 다 없으면 요약 없음
        return new Result(FallbackType.NONE, null);
    }

    /**
     * meta 없이 정제 본문의 앞 문단 발췌만으로 대체 요약을 고른다(직접 넣은 본문, PRD FR-18).
     * 문단이 없으면 (NONE, null)이다.
     */
    public static Result pickExcerpt(String sanitizedHtml) {
        String excerpt = excerpt(sanitizedHtml);
        if (excerpt == null) {
            return new Result(FallbackType.NONE, null);
        }
        return new Result(FallbackType.EXCERPT, truncate(excerpt));
    }

    // 선택한 meta의 content를 앞뒤 공백을 지워 돌려준다. 없거나 비어 있으면 null
    private static String metaContent(Document document, String cssQuery) {
        Element element = document.selectFirst(cssQuery);
        if (element == null) {
            return null;
        }
        return blankToNull(element.attr("content"));
    }

    // 정제 본문의 <p> 글자를 앞에서 3개까지 모은다. 글자가 없는 <p>는 건너뛴다
    private static String excerpt(String sanitizedHtml) {
        if (sanitizedHtml == null) {
            return null;
        }
        List<String> paragraphs = new ArrayList<>();
        for (Element p : Jsoup.parseBodyFragment(sanitizedHtml).select("p")) {
            String text = blankToNull(p.text());
            if (text != null) {
                paragraphs.add(text);
                if (paragraphs.size() == MAX_PARAGRAPHS) {
                    break;
                }
            }
        }
        if (paragraphs.isEmpty()) {
            return null;
        }
        return String.join("\n", paragraphs);
    }

    // &nbsp;(U+00A0)도 공백으로 보고 앞뒤를 지운다. 비면 null
    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.replace('\u00A0', ' ').strip();
        if (stripped.isEmpty()) {
            return null;
        }
        return stripped;
    }

    // 500자에서 자른다. 서로게이트 쌍(이모지 등)의 중간에서는 자르지 않는다
    private static String truncate(String value) {
        if (value.length() <= MAX_LENGTH) {
            return value;
        }
        int end = MAX_LENGTH;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}
