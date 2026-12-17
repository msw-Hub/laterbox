package com.laterbox.article.domain.rule;

import org.apache.tika.readability.Article;
import org.apache.tika.readability.Readability;
import org.apache.tika.readability.ReadabilityLimitException;
import org.apache.tika.readability.ReadabilityOptions;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.util.regex.Pattern;

/**
 * 수집한 문서에서 본문 요소를 골라 XSS가 없는 HTML로 정제한다(PRD 5.3, FR-03, Task 056·110).
 * 스프링·DB 없이 입력만으로 결과가 정해진다. 허용 목록(Safelist)은 기본 프리셋을 쓰지 않고 태그·속성·스킴을 모두 직접 적는다.
 * 본문은 tika-readability(Mozilla Readability 방식)로 먼저 고르고, 못 고르면 기존 규칙(article → main → body)으로 되돌린다.
 */
public final class ContentSanitizer {

    private static final Safelist SAFELIST = createSafelist();

    // Readability 결과를 쓰는 최소 글자 수. 본문이 스크립트에만 있는 페이지에서 제목 한 줄만 돌아오는 것을 거른다(개발자 결정 2026-12-17)
    static final int MIN_READABLE_TEXT_LENGTH = 200;
    // 비정상적으로 큰 문서에서 CPU·메모리를 오래 쓰지 않도록 두는 상한. 넘으면 기존 규칙으로 되돌린다
    static final int MAX_ELEMS_TO_PARSE = 50_000;
    static final long MAX_TEXT_SCANNED = 10_000_000L;

    // 요소를 화면에서 완전히 감추는 인라인 스타일. opacity:0은 서서히 나타나는 효과에도 쓰여 넣지 않는다
    private static final Pattern HIDING_STYLE = Pattern.compile(
            "(?i)(^|;)\\s*(display\\s*:\\s*none|visibility\\s*:\\s*hidden)\\s*(!\\s*important\\s*)?(;|$)");

    /** 본문 영역을 어떻게 골랐는지. 추출 로그와 측정(DEVLOG)에 쓴다. */
    public enum PickMethod {
        READABILITY,      // Readability가 고른 영역
        FALLBACK_NULL,    // Readability가 본문을 찾지 못함
        FALLBACK_SHORT,   // Readability 결과가 최소 글자 수 미만
        FALLBACK_LIMIT,   // 문서가 처리량 상한을 넘음(예상 가능한 실패)
        FALLBACK_ERROR,   // 그 밖의 Readability 실행 중 예외(라이브러리 버그 등 예외 상황)
        MANUAL            // 사용자가 붙여넣은 HTML(본문 고르기를 하지 않음, Task 111)
    }

    private ContentSanitizer() {
    }

    /**
     * 정제 결과. 비어 있으면 html은 빈 문자열이다.
     *
     * @param html      정제한 HTML(저장은 Task 057)
     * @param truncated 상한을 넘어 잘랐는지
     * @param empty     정제 후 보이는 글자가 없는지(EMPTY_CONTENT, PRD 4.6)
     * @param method    본문 영역을 고른 방법
     * @param reason    예외로 되돌렸을 때 예외 클래스 이름(로그용, 메시지·본문은 담지 않는다). 아니면 null
     */
    public record Result(String html, boolean truncated, boolean empty, PickMethod method, String reason) {
    }

    // 고른 본문 HTML(정제 전), 고른 방법, 예외로 되돌린 이유
    private record Picked(String html, PickMethod method, String reason) {
    }

    /**
     * 본문 영역(Readability, 못 고르면 article → main → body)의 HTML을 정제하고, 상한을 넘으면 잘라 한 번 더 정제한다.
     * 상대 링크는 문서의 baseUri 기준 절대 주소가 된다. 예: {@code <a href="/a">} + base https://x.com/p → https://x.com/a
     */
    public static Result sanitize(Document document, int maxLength) {
        // 1. 상한이 0 이하이면 자를 수 없으므로 설정 오류다
        if (maxLength <= 0) {
            throw new IllegalArgumentException("본문 상한은 1 이상이어야 한다: " + maxLength);
        }

        // 2. 화면에서 숨긴 글을 뺀 뒤 본문 영역을 고른다(PRD FR-03, Task 110). 못 고르면 기존 규칙으로 되돌린다
        Document visible = document.clone(); // 호출한 쪽의 문서는 고치지 않는다
        removeHidden(visible);
        Picked picked = pick(visible);

        // 3. Safelist로 정제하고 빈 본문 판정·상한 자르기를 한다
        String cleaned = clean(picked.html(), document.location());
        return finish(cleaned, document.location(), maxLength, picked.method(), picked.reason());
    }

    /**
     * 사용자가 붙여넣은 HTML을 같은 Safelist로 정제한다(PRD FR-18, Task 111). 본문 고르기(Readability)는 하지 않는다.
     * 상대 링크는 문서의 위치가 아니라 넘겨 준 baseUri(글의 원래 주소) 기준 절대 주소가 된다.
     */
    public static Result sanitizeHtml(String html, String baseUri, int maxLength) {
        // 1. 상한이 0 이하이면 자를 수 없으므로 설정 오류다
        if (maxLength <= 0) {
            throw new IllegalArgumentException("본문 상한은 1 이상이어야 한다: " + maxLength);
        }
        // 2. 화면에서 숨긴 글을 뺀다
        Document document = Jsoup.parseBodyFragment(html, baseUri);
        document.outputSettings().prettyPrint(false);
        removeHidden(document);
        // 3. 정제하고 빈 본문 판정·상한 자르기를 한다
        String cleaned = clean(document.body().html(), baseUri);
        return finish(cleaned, baseUri, maxLength, PickMethod.MANUAL, null);
    }

    // 숨긴 요소를 지운다. 정제는 style·hidden 속성만 지우고 안의 글자는 남기므로, 그 전에 요소째 뺀다.
    // 보이지 않는 글은 읽는 사람 모르게 요약 AI에게 지시를 넣는 데 쓰인다(PRD 5.4). 스타일시트로 숨긴 것은 알 수 없다.
    // hidden="until-found"는 접힌 본문에 쓰여 남긴다.
    // 지운 뒤 남는 글이 적어도 원본으로 되돌리지 않는다. 보이는 글을 짧게 써서 방어를 끄는 길이 되기 때문이다.
    // 본문 전체를 숨겨 두는 페이지는 EMPTY_CONTENT가 되고 사용자가 직접 넣는다(개발자 결정 2026-12-18)
    private static void removeHidden(Document document) {
        for (Element element : document.body().select("[hidden], [style]")) {
            boolean hidden = (element.hasAttr("hidden") && !element.attr("hidden").equalsIgnoreCase("until-found"))
                    || HIDING_STYLE.matcher(element.attr("style")).find();
            if (hidden && element != document.body()) {
                element.remove();
            }
        }
    }

    // 정제한 결과의 빈 본문 판정과 상한 자르기(자동 수집과 직접 넣기가 같이 쓴다)
    private static Result finish(String cleaned, String baseUri, int maxLength, PickMethod method, String reason) {
        // 1. 보이는 글자가 없으면 빈 본문이다(PRD 4.6 EMPTY_CONTENT)
        if (isBlankText(cleaned)) {
            return new Result("", false, true, method, reason);
        }

        // 2. 상한 이하이면 그대로 돌려준다
        if (cleaned.length() <= maxLength) {
            return new Result(cleaned, false, false, method, reason);
        }

        // 3. 상한을 넘으면 자른다(PRD 6.2). 잘라낸 앞부분이 공백뿐일 수 있어 한 번 더 빈 본문인지 본다
        String truncated = truncate(cleaned, baseUri, maxLength);
        if (isBlankText(truncated)) {
            return new Result("", false, true, method, reason);
        }
        return new Result(truncated, true, false, method, reason);
    }

    // 본문 영역 고르기: Readability → (없음·짧음·예외면) 원본 문서에 기존 규칙
    private static Picked pick(Document document) {
        // 1. Readability는 입력 문서를 고치므로 복사본을 넘긴다. 되돌림은 고치지 않은 원본으로 한다
        Document copy = document.clone();
        // 2. <base>가 링크 기준 주소를 바꾸지 못하게 지운다. Readability는 base 기준으로 링크를 미리 절대 주소로 바꾸기 때문이다
        copy.select("base").remove();
        ReadabilityOptions options = new ReadabilityOptions()
                .documentUri(document.location())
                .maxElemsToParse(MAX_ELEMS_TO_PARSE)
                .maxTextScanned(MAX_TEXT_SCANNED);

        // 3. 실행 중 예외는 기존 규칙으로 되돌린다. 상한 초과와 그 밖의 예외를 나눠 호출한 쪽이 심각도를 달리 남긴다
        Article article;
        try {
            article = new Readability(copy, options).parse();
        } catch (ReadabilityLimitException e) {
            return new Picked(pickRoot(document).html(), PickMethod.FALLBACK_LIMIT, e.getClass().getSimpleName());
        } catch (RuntimeException e) {
            return new Picked(pickRoot(document).html(), PickMethod.FALLBACK_ERROR, e.getClass().getSimpleName());
        }

        // 4. 본문을 찾지 못했으면 기존 규칙
        if (article == null || article.contentHtml() == null) {
            return new Picked(pickRoot(document).html(), PickMethod.FALLBACK_NULL, null);
        }

        // 5. 공백을 하나로 줄인 글자 수가 기준 미만이면 기존 규칙(제목 한 줄만 돌아오는 경우)
        if (visibleLength(article.textContent()) < MIN_READABLE_TEXT_LENGTH) {
            return new Picked(pickRoot(document).html(), PickMethod.FALLBACK_SHORT, null);
        }
        return new Picked(article.contentHtml(), PickMethod.READABILITY, null);
    }

    // 연속 공백(줄바꿈·&nbsp; 포함)을 하나로 줄이고 앞뒤를 지운 글자 수
    private static int visibleLength(String text) {
        if (text == null) {
            return 0;
        }
        return text.replace('\u00A0', ' ').replaceAll("\\s+", " ").strip().length();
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

    // 기존 규칙(되돌림용): article → main → body (개발자 결정 2026-12-16)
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
