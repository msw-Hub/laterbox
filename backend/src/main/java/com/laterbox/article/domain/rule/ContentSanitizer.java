package com.laterbox.article.domain.rule;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

/**
 * 수집한 문서에서 본문 요소를 골라 XSS가 없는 HTML로 정제한다(PRD 5.3, FR-03, Task 056).
 * 스프링·DB 없이 입력만으로 결과가 정해진다. 허용 목록(Safelist)은 기본 프리셋을 쓰지 않고 태그·속성·스킴을 모두 직접 적는다.
 */
public final class ContentSanitizer {

    private static final Safelist SAFELIST = createSafelist();

    private ContentSanitizer() {
    }

    /**
     * 정제 결과. 비어 있으면 html은 빈 문자열이다.
     *
     * @param html      정제한 HTML(저장은 Task 057)
     * @param truncated 상한을 넘어 잘랐는지
     * @param empty     정제 후 보이는 글자가 없는지(EMPTY_CONTENT, PRD 4.6)
     */
    public record Result(String html, boolean truncated, boolean empty) {
    }

    /**
     * 본문 요소(article → main → body)의 안쪽 HTML을 정제하고, 상한을 넘으면 잘라 한 번 더 정제한다.
     * 상대 링크는 문서의 baseUri 기준 절대 주소가 된다. 예: {@code <a href="/a">} + base https://x.com/p → https://x.com/a
     */
    public static Result sanitize(Document document, int maxLength) {
        // 1. 상한이 0 이하이면 자를 수 없으므로 설정 오류다
        if (maxLength <= 0) {
            throw new IllegalArgumentException("본문 상한은 1 이상이어야 한다: " + maxLength);
        }

        // 2. 본문 요소를 고른다(PRD FR-03, 개발자 결정 2026-12-16). body는 항상 있다
        Element root = pickRoot(document);

        // 3. Safelist로 정제한다. 상대 링크는 baseUri로 절대 주소가 된다(preserveRelativeLinks=false)
        String cleaned = clean(root.html(), document.location());

        // 4. 보이는 글자가 없으면 빈 본문이다(PRD 4.6 EMPTY_CONTENT)
        if (isBlankText(cleaned)) {
            return new Result("", false, true);
        }

        // 5. 상한 이하이면 그대로 돌려준다
        if (cleaned.length() <= maxLength) {
            return new Result(cleaned, false, false);
        }

        // 6. 상한을 넘으면 자른다(PRD 6.2). 잘라낸 앞부분이 공백뿐일 수 있어 한 번 더 빈 본문인지 본다
        String truncated = truncate(cleaned, document.location(), maxLength);
        if (isBlankText(truncated)) {
            return new Result("", false, true);
        }
        return new Result(truncated, true, false);
    }

    // 잘라낸 문자열은 태그가 끊겨 있으므로 한 번 더 정제해 닫는다(PRD 6.2). 닫는 태그와 이스케이프로 길어지면 그만큼 더 줄여 반복한다
    private static String truncate(String cleaned, String baseUri, int maxLength) {
        int cut = maxLength;
        while (true) {
            int end = cut;
            // 서로게이트 쌍(이모지 등)의 중간에서 자르지 않는다
            if (end > 0 && end < cleaned.length() && Character.isHighSurrogate(cleaned.charAt(end - 1))) {
                end--;
            }
            String result = clean(cleaned.substring(0, end), baseUri);
            if (result.length() <= maxLength || end == 0) {
                return result;
            }
            // 넘친 만큼 더 줄이고 다시 시도한다. 닫는 태그가 많아 넘친 양이 자른 위치보다 크면 절반으로 줄인다(음수 위치 방지)
            int next = end - (result.length() - maxLength);
            if (next <= 0) {
                cut = end / 2;
            } else {
                cut = next;
            }
        }
    }

    // 본문 요소 고르기: article → main → body
    private static Element pickRoot(Document document) {
        Element article = document.selectFirst("article");
        if (article != null) {
            return article;
        }
        Element main = document.selectFirst("main");
        if (main != null) {
            return main;
        }
        return document.body();
    }

    // 줄바꿈·들여쓰기를 새로 넣지 않도록 prettyPrint를 끄고 정제한다
    private static String clean(String html, String baseUri) {
        return Jsoup.clean(html, baseUri, SAFELIST, new Document.OutputSettings().prettyPrint(false));
    }

    // 보이는 글자가 없는지 본다. &nbsp;(U+00A0)는 isBlank가 공백으로 보지 않아 일반 공백으로 바꿔서 본다
    private static boolean isBlankText(String html) {
        String text = Jsoup.parseBodyFragment(html).text().replace('\u00A0', ' ');
        return text.isBlank();
    }

    // 허용 목록: 아래에 적은 것만 남고 나머지(img·video·iframe·script·style·svg 등)는 태그째 사라진다
    private static Safelist createSafelist() {
        return new Safelist()
                .addTags("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "blockquote", "pre", "code",
                        "a", "strong", "em", "b", "i", "br")
                .addAttributes("a", "href")
                .addProtocols("a", "href", "http", "https")
                .addEnforcedAttribute("a", "rel", "noopener noreferrer")
                .preserveRelativeLinks(false);
    }
}
