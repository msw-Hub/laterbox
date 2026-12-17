package com.laterbox.article.domain.rule;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 사용자가 붙여넣은 본문으로 저장할 HTML을 만든다(PRD FR-18, docs/API.md 22번 "본문 만들기", Task 111).
 * 스프링·DB 없이 입력만으로 결과가 정해진다. 붙여넣은 HTML도 외부에서 수집한 HTML처럼 믿지 않는다.
 */
public final class ManualContentBuilder {

    // 블록 요소가 안에 있는 div는 문단으로 바꾸지 않는다(p 안에 p가 들어가면 정제 때 빈 문단이 생긴다)
    private static final String BLOCK_SELECTOR =
            "p, h1, h2, h3, h4, h5, h6, ul, ol, li, blockquote, pre, div, table, section, article, header, footer";
    private static final Pattern BLANK_LINE = Pattern.compile("\\n[ \\t\\u00A0\\u3000]*\\n[\\s\\u00A0\\u3000]*");

    private ManualContentBuilder() {
    }

    /**
     * 만든 결과. html이 비어 있으면 쓸 수 있는 글자가 없는 것이다.
     *
     * @param html      정제한 본문 HTML
     * @param truncated 상한을 넘어 잘랐는지
     * @param usedHtml  붙여넣은 HTML을 썼는지(false면 일반 텍스트)
     * @param htmlError 붙여넣은 HTML 처리 중 예외가 나 텍스트로 넘어갔을 때 예외 클래스 이름(로그용, 메시지·본문 없음). 아니면 null
     */
    public record Built(String html, boolean truncated, boolean usedHtml, String htmlError) {
    }

    /**
     * 본문을 만든다. 붙여넣은 HTML이 있으면 다듬어 정제하고, 없거나 정제 후 비면 일반 텍스트를 문단으로 만든다.
     * 예: html 없음 + text "가\n\n나\n다" → {@code <p>가</p><p>나<br>다</p>}
     */
    public static Built build(String text, String html, String originalUrl, int maxLength) {
        // 1. 붙여넣은 HTML이 있으면 먼저 시도한다
        if (html != null && !html.isBlank()) {
            String[] error = new String[1];
            ContentSanitizer.Result fromHtml = fromHtml(html, originalUrl, maxLength, error);
            if (fromHtml != null && !fromHtml.empty()) {
                return new Built(fromHtml.html(), fromHtml.truncated(), true, null);
            }
            // 예외로 넘어간 경우 호출한 쪽이 warn으로 남기도록 예외 클래스 이름을 담는다
            ContentSanitizer.Result fallback = fromText(text, originalUrl, maxLength);
            return new Built(fallback.html(), fallback.truncated(), false, error[0]);
        }

        // 2. 없거나 쓸 수 없으면 일반 텍스트를 문단으로 만든다
        ContentSanitizer.Result fromText = fromText(text, originalUrl, maxLength);
        return new Built(fromText.html(), fromText.truncated(), false, null);
    }

    // HTML 경로: 다듬고 정제한다. 파서 예외(너무 깊은 중첩 등)는 null로 돌려 텍스트 경로로 넘어가게 하고 예외 클래스 이름을 error에 담는다
    private static ContentSanitizer.Result fromHtml(String html, String originalUrl, int maxLength, String[] error) {
        try {
            // 1. 링크 기준 주소를 글의 원래 주소로 두고 파싱한다
            Document document = Jsoup.parseBodyFragment(removeNul(html), originalUrl);
            document.outputSettings().prettyPrint(false);

            // 2. <base>가 링크 기준 주소를 바꾸지 못하게 지운다
            document.select("base").remove();

            // 3. Google Docs가 전체를 감싸는 굵은 글씨 래퍼를 벗긴다(그대로 두면 글 전체가 굵게 저장된다)
            for (Element wrapper : document.select("b[id^=docs-internal-guid-]")) {
                wrapper.unwrap();
            }

            // 4. 블록 자식이 없는 div만 안쪽부터 p로 바꾼다. 나머지 div는 정제 때 태그만 벗겨진다(unwrap을 반복하지 않는다)
            List<Element> divs = new ArrayList<>(document.select("div"));
            for (int i = divs.size() - 1; i >= 0; i--) {
                Element div = divs.get(i);
                if (!hasBlockInside(div)) {
                    div.tagName("p");
                }
            }

            // 5. 원래 주소를 직접 넘겨 같은 허용 목록으로 정제한다
            return ContentSanitizer.sanitizeHtml(document.body().html(), originalUrl, maxLength);
        } catch (RuntimeException e) {
            error[0] = e.getClass().getSimpleName();
            return null;
        }
    }

    // select는 자기 자신도 결과에 넣을 수 있어, 자기 자신을 뺀 블록 요소가 안에 있는지 본다
    private static boolean hasBlockInside(Element div) {
        for (Element found : div.select(BLOCK_SELECTOR)) {
            if (found != div) {
                return true;
            }
        }
        return false;
    }

    // 텍스트 경로: 빈 줄로 문단을 나누고 줄바꿈은 <br>로 한다. DOM으로 만들어 글자가 HTML로 해석되지 않는다
    private static ContentSanitizer.Result fromText(String text, String originalUrl, int maxLength) {
        // 1. 줄바꿈을 통일하고 빈 줄(공백만 있는 줄 포함)로 문단을 나눈다
        String normalized = removeNul(text).replace("\r\n", "\n").replace('\r', '\n').strip();
        String[] paragraphs = BLANK_LINE.split(normalized);

        // 2. 문단마다 p를 만든다. 글자는 appendText가 출력할 때 이스케이프한다
        Document document = Document.createShell(originalUrl);
        document.outputSettings().prettyPrint(false);
        for (String paragraph : paragraphs) {
            if (paragraph.replace('\u00A0', ' ').isBlank()) {
                continue;
            }
            Element p = document.body().appendElement("p");
            String[] lines = paragraph.strip().split("\n");
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    p.appendElement("br");
                }
                p.appendText(lines[i].strip());
            }
        }

        // 3. 같은 허용 목록으로 정제한다
        return ContentSanitizer.sanitizeHtml(document.body().html(), originalUrl, maxLength);
    }

    // PostgreSQL은 NUL 글자를 저장하지 못한다
    private static String removeNul(String value) {
        return value.replace("\u0000", "");
    }
}
