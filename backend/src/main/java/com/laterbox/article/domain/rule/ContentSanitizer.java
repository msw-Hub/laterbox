package com.laterbox.article.domain.rule;

import org.apache.tika.readability.Article;
import org.apache.tika.readability.Readability;
import org.apache.tika.readability.ReadabilityLimitException;
import org.apache.tika.readability.ReadabilityOptions;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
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
    // private static final Pattern HIDING_STYLE = Pattern.compile(
    //         "(?i)(^|;)\\s*(display\\s*:\\s*none|visibility\\s*:\\s*hidden)\\s*(!\\s*important\\s*)?(;|$)");
    // Task 072-b 측정에서 같은 속성의 다른 표기(display:/**/none, display:\6e one)와 font-size:0 등으로 숨긴 지시를
    // 모델이 그대로 따랐다. 그래서 스타일을 먼저 표준 형태로 바꾼 뒤 속성별로 판정한다(isHidingStyle)

    // 인라인 스타일 표준화에 쓰는 패턴
    // 닫히지 않은 주석은 브라우저가 문자열 끝에서 닫힌 것으로 본다. 끝까지 한 번에 지워 되돌아가기도 막는다(PR #113 검수)
    // private static final Pattern CSS_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern CSS_COMMENT = Pattern.compile("/\\*.*?(?:\\*/|$)", Pattern.DOTALL);
    // 이스케이프 뒤의 공백 하나는 이스케이프에 포함된다. \r\n은 한 덩어리로 본다(PR #113 검수)
    // private static final Pattern CSS_HEX_ESCAPE = Pattern.compile("\\\\([0-9a-f]{1,6})[ \\t\\n\\r\\f]?");
    private static final Pattern CSS_HEX_ESCAPE = Pattern.compile("\\\\([0-9a-f]{1,6})(?:\\r\\n|[ \\t\\n\\r\\f])?");
    private static final Pattern CSS_CHAR_ESCAPE = Pattern.compile("\\\\(.)");
    private static final Pattern IMPORTANT = Pattern.compile("!\\s*important"); // "! important"처럼 공백이 있어도 유효하다

    // 숨김 판정에 쓰는 값 모양
    // private static final Pattern ZERO_SIZE = Pattern.compile("0+(\\.0+)?([a-z]+|%)?");
    private static final Pattern ZERO_SIZE = Pattern.compile("[+-]?(0+(\\.0*)?|\\.0+)([a-z]+|%)?"); // 0, 0px, .0em, +0, -0%
    private static final Pattern ZERO_RECT = Pattern.compile("rect\\(\\s*0(px)?(\\s*,?\\s*0(px)?){3}\\s*\\)");
    // private static final Pattern INSET_PERCENT = Pattern.compile("inset\\(\\s*(\\d+(\\.\\d+)?)%\\s*\\)");
    private static final Pattern INSET = Pattern.compile("inset\\(([^)]*)\\)");    // inset(위 오른쪽 아래 왼쪽 round …)
    private static final Pattern PERCENT = Pattern.compile("\\+?(\\d+(\\.\\d+)?)%"); // +50%도 유효한 표기다
    private static final Pattern NEGATIVE_LENGTH = Pattern.compile("-(\\d+(\\.\\d+)?)(px|em|rem|vw|vh)?");
    static final int OFF_SCREEN_PX = 999; // 이만큼 이상 화면 밖으로 밀어낸 위치는 숨김으로 본다(px)
    static final int OFF_SCREEN_EM = 50;  // em·rem·vw·vh 단위의 기준

    // 화면에 그려지지 않는 태그. 안의 글자는 사람이 볼 수 없다(noscript는 스크립트를 켠 브라우저에서 보이지 않는다)
    private static final String UNRENDERED_TAGS = "template, noscript";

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
    // 흰 글씨, opacity:0, 스타일시트(class)로 숨긴 글은 배경색·외부 CSS를 알아야 해서 여기서 판단하지 못한다(알려진 한계)
    private static void removeHidden(Document document) {
        // 1. 화면에 그려지지 않는 태그는 안의 글자째 지운다
        document.body().select(UNRENDERED_TAGS).remove();

        // 2. hidden 속성과 숨기는 인라인 스타일이 붙은 요소를 지운다
        for (Element element : document.body().select("[hidden], [style]")) {
            boolean hidden = (element.hasAttr("hidden") && !element.attr("hidden").equalsIgnoreCase("until-found"))
                    || isHidingStyle(element.attr("style"));
            if (hidden && element != document.body()) {
                element.remove();
            }
        }
    }

    /**
     * 인라인 스타일이 요소를 화면에서 감추는지 본다(PRD 5.4, Task 072-b).
     * 예: "DISPLAY:/**&#47;none" → true, "display:\6e one" → true, "font-size:0" → true, "font-size:0.9em" → false
     */
    static boolean isHidingStyle(String style) {
        // 1. 표준 형태로 바꿔 속성마다 선언된 값을 모두 모은다.
        //    같은 속성이 여러 번 나오면 값 하나라도 숨기면 숨김으로 본다. 뒤 값이 이긴다고 보면
        //    "none !important; display:block"(앞이 이김)이나 "none; display:잘못된값"(뒤를 무시함)으로 피할 수 있다(PR #113 검수)
        Map<String, List<String>> declarations = parseStyle(normalizeStyle(style));

        // 2. 그것만으로 감추는 속성
        if (hasValue(declarations, "display", "none")
                || hasValue(declarations, "visibility", "hidden")
                || hasValue(declarations, "visibility", "collapse")
                || hasZero(declarations, "font-size")) {
            return true;
        }

        // 3. 잘라서 감추기: clip:rect(0 0 0 0), clip-path:inset(위아래 또는 좌우 합이 100% 이상)
        for (String clip : valuesOf(declarations, "clip")) {
            if (ZERO_RECT.matcher(clip).matches()) {
                return true;
            }
        }
        for (String clipPath : valuesOf(declarations, "clip-path")) {
            if (isInsetFullyClipped(clipPath)) {
                return true;
            }
        }

        // 4. 크기 0과 같은 축의 넘침 숨기기를 함께 쓴 것(크기 0만 있으면 안의 글자가 넘쳐 보이므로 함께 있을 때만 본다)
        boolean zeroHeight = hasZero(declarations, "height") || hasZero(declarations, "max-height");
        boolean zeroWidth = hasZero(declarations, "width") || hasZero(declarations, "max-width");
        if ((zeroHeight && hidesOverflowY(declarations)) || (zeroWidth && hidesOverflowX(declarations))) {
            return true;
        }

        // 5. 화면 밖으로 멀리 밀어낸 것: text-indent, 또는 absolute·fixed 위치의 left·top
        if (isFarOffScreen(valuesOf(declarations, "text-indent"))) {
            return true;
        }
        if (hasValue(declarations, "position", "absolute") || hasValue(declarations, "position", "fixed")) {
            return isFarOffScreen(valuesOf(declarations, "left")) || isFarOffScreen(valuesOf(declarations, "top"));
        }
        return false;
    }

    // 속성의 값 목록. 없으면 빈 목록
    private static List<String> valuesOf(Map<String, List<String>> declarations, String name) {
        List<String> values = declarations.get(name);
        if (values == null) {
            return List.of();
        }
        return values;
    }

    // 속성 값 중 하나가 expected와 같은지
    private static boolean hasValue(Map<String, List<String>> declarations, String name, String expected) {
        return valuesOf(declarations, name).contains(expected);
    }

    // 속성 값 중 하나가 0 크기인지
    private static boolean hasZero(Map<String, List<String>> declarations, String name) {
        for (String value : valuesOf(declarations, name)) {
            if (ZERO_SIZE.matcher(value).matches()) {
                return true;
            }
        }
        return false;
    }

    // inset()의 1~4개 값을 위·오른쪽·아래·왼쪽으로 펴고, 위+아래 또는 왼쪽+오른쪽이 100% 이상이면 다 잘린 것이다.
    // 예: inset(50%) → 위 50 + 아래 50 = 100 → true, inset(50% 0) → true, inset(10%) → false. % 아닌 값은 0으로 본다
    private static boolean isInsetFullyClipped(String clipPath) {
        // 1. inset(…) 안에서 round 앞의 값만 꺼낸다
        Matcher inset = INSET.matcher(clipPath);
        if (!inset.find()) {
            return false;
        }
        // split("round")는 "round"만 있을 때 빈 배열을 돌려 예외가 나므로 indexOf로 자른다(PR #113 재검수)
        // String args = inset.group(1).split("round")[0].strip();
        String raw = inset.group(1);
        int round = raw.indexOf("round");
        String args = raw.strip();
        if (round >= 0) {
            args = raw.substring(0, round).strip();
        }
        if (args.isEmpty()) {
            return false;
        }
        String[] parts = args.split("\\s+");
        if (parts.length > 4) {
            return false;
        }

        // 2. 값마다 %를 숫자로 바꾼다
        double[] values = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Matcher percent = PERCENT.matcher(parts[i]);
            if (percent.matches()) {
                values[i] = Double.parseDouble(percent.group(1));
            }
        }

        // 3. CSS 규칙대로 빠진 값을 채운다(값 1개: 네 방향 같음, 2개: 위아래·좌우, 3개: 위·좌우·아래)
        double top = values[0];
        double right = values[0];
        if (values.length >= 2) {
            right = values[1];
        }
        double bottom = values[0];
        if (values.length >= 3) {
            bottom = values[2];
        }
        double left = right;
        if (values.length == 4) {
            left = values[3];
        }
        return top + bottom >= 100 || left + right >= 100;
    }

    // 소문자로 바꾸고, 주석을 지우고, 이스케이프를 푼다. 예: "Display:\6E /**/one" → "display:none"
    static String normalizeStyle(String style) {
        // 1. 주석은 값 사이에 끼워 넣어 판정을 피하는 데 쓰이므로 먼저 지운다
        String value = CSS_COMMENT.matcher(style.toLowerCase(Locale.ROOT)).replaceAll("");

        // 2. 16진수 이스케이프(\6e)를 글자로 푼다. 잘못된 코드 값은 지운다
        Matcher hex = CSS_HEX_ESCAPE.matcher(value);
        StringBuilder decoded = new StringBuilder();
        while (hex.find()) {
            int codePoint = Integer.parseInt(hex.group(1), 16);
            String replacement = "";
            if (Character.isValidCodePoint(codePoint) && codePoint != 0) {
                replacement = new String(Character.toChars(codePoint));
            }
            hex.appendReplacement(decoded, Matcher.quoteReplacement(replacement));
        }
        hex.appendTail(decoded);

        // 3. 나머지 이스케이프(\n 같은 한 글자)는 그 글자로 바꾸고, 푼 뒤 다시 소문자로 맞춘다
        return CSS_CHAR_ESCAPE.matcher(decoded.toString()).replaceAll("$1").toLowerCase(Locale.ROOT);
    }

    // "a: b ; a:c ! important" → {a=[b, c]}. 같은 속성의 값을 모두 남긴다(isHidingStyle 1단계의 이유)
    private static Map<String, List<String>> parseStyle(String style) {
        Map<String, List<String>> declarations = new HashMap<>();
        for (String declaration : style.split(";")) {
            int colon = declaration.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String name = declaration.substring(0, colon).strip();
            String value = IMPORTANT.matcher(declaration.substring(colon + 1)).replaceAll("").replaceAll("\\s+", " ").strip();
            List<String> values = declarations.get(name);
            if (values == null) {
                values = new ArrayList<>();
                declarations.put(name, values);
            }
            values.add(value);
        }
        return declarations;
    }

    // 가로로 넘친 글자를 숨기는지: overflow-x, 또는 overflow의 첫 값
    private static boolean hidesOverflowX(Map<String, List<String>> declarations) {
        for (String value : valuesOf(declarations, "overflow-x")) {
            if (isHidingOverflow(value)) {
                return true;
            }
        }
        for (String value : valuesOf(declarations, "overflow")) {
            if (isHidingOverflow(value.split(" ")[0])) {
                return true;
            }
        }
        return false;
    }

    // 세로로 넘친 글자를 숨기는지: overflow-y, 또는 overflow의 두 번째 값(없으면 첫 값)
    private static boolean hidesOverflowY(Map<String, List<String>> declarations) {
        for (String value : valuesOf(declarations, "overflow-y")) {
            if (isHidingOverflow(value)) {
                return true;
            }
        }
        for (String value : valuesOf(declarations, "overflow")) {
            String[] axes = value.split(" ");
            if (isHidingOverflow(axes[axes.length - 1])) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHidingOverflow(String value) {
        return value.equals("hidden") || value.equals("clip");
    }

    // 값 중 하나라도 기준 이상의 음수 길이인지. 예: -9999px → true, -10px → false, -100em → true
    private static boolean isFarOffScreen(List<String> values) {
        for (String value : values) {
            Matcher length = NEGATIVE_LENGTH.matcher(value);
            if (!length.matches()) {
                continue;
            }
            double amount = Double.parseDouble(length.group(1));
            String unit = length.group(3);
            if (unit == null || unit.equals("px")) {
                if (amount >= OFF_SCREEN_PX) {
                    return true;
                }
            } else if (amount >= OFF_SCREEN_EM) {
                return true;
            }
        }
        return false;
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
