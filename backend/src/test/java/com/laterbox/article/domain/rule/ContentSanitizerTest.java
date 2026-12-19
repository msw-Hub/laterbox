package com.laterbox.article.domain.rule;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 본문 정제(Task 056·110). 막는 사고: 수집한 페이지의 스크립트·위험 링크가 그대로 저장돼 화면에서 실행되는 것(XSS),
 * 상한을 넘은 본문이 저장되거나 잘린 태그가 화면을 깨뜨리는 것, 로고·메뉴·댓글을 본문으로 잘못 고르는 것.
 * 짧은 본문은 Readability 결과가 기준(200자) 미만이라 기존 규칙(article → main → body) 경로를 탄다.
 */
class ContentSanitizerTest {

    private static final String BASE = "https://example.com/post/1";
    private static final int LIMIT = 200_000;

    // Readability가 본문으로 고를 만큼 긴 문단들(쉼표가 많은 문장 4개, 합계 200자 이상)
    private static final String ARTICLE_BODY =
            "<p>작업 큐는 저장 요청을 받은 뒤, 본문 수집과 요약을 따로 처리하도록 나눠 두었고, 실패하면 정해진 횟수만큼 다시 시도한다.</p>"
                    + "<p>외부 주소를 요청할 때는, 내부망으로 향하는 요청을 막기 위해, 주소를 해석한 결과를 먼저 확인하고 연결한다.</p>"
                    + "<p>받은 문서는 허용한 태그만 남기고 정제하며, 스크립트와 스타일, 이미지는 모두 지운 뒤 저장한다.</p>"
                    + "<p>읽기 화면은 정제한 본문을 보여 주고, 요약은 일반 텍스트로만 표시해, 화면에서 실행되는 코드가 없게 한다.</p>";

    private static ContentSanitizer.Result sanitize(String bodyHtml, int limit) {
        return ContentSanitizer.sanitize(Jsoup.parse("<html><body>" + bodyHtml + "</body></html>", BASE), limit);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "<p>글</p><script>alert(1)</script>                          | script",
            "<p>글</p><img src=x onerror=alert(1)>                       | onerror",
            "<p>글</p><img src=x onerror=alert(1)>                       | <img",
            "<p onClIcK=alert(1)>글</p>                                  | onclick",
            "<a href=\"javascript:alert(1)\">글</a>                      | javascript",
            "<a href=\"JaVaScRiPt:alert(1)\">글</a>                      | script:",
            "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">글</a>       | data:",
            "<p>글</p><iframe srcdoc=\"<script>alert(1)</script>\"></iframe> | iframe",
            "<p style=\"background:url(x)\">글</p>                       | style",
            "<p>글</p><svg onload=alert(1)><circle/></svg>               | svg",
            "<p>글</p><style>p{color:red}</style>                        | <style",
            "<p>글</p><object data=x></object><embed src=x>              | embed",
            "<p>글</p><video src=x></video><audio src=x></audio>         | src=",
            "<p href=\"https://evil.example/\">글</p>                    | href",
            "<p src=x srcdoc=\"<b>x</b>\">글</p>                         | src"
    })
    void 위험한_요소와_속성은_결과에_남지_않는다(String bodyHtml, String forbidden) {
        // when: 짧은 본문(되돌림 경로)과 긴 본문 안에 섞인 경우(Readability 경로)
        ContentSanitizer.Result shortResult = sanitize(bodyHtml, LIMIT);
        ContentSanitizer.Result longResult = sanitize("<article>" + ARTICLE_BODY + bodyHtml + "</article>", LIMIT);

        // then
        assertThat(shortResult.html().toLowerCase()).doesNotContain(forbidden.strip());
        assertThat(shortResult.empty()).isFalse();
        assertThat(longResult.method()).isEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(longResult.html().toLowerCase()).doesNotContain(forbidden.strip());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "  javascript:alert(1)",
            "java&#x09;script:alert(1)",
            "&#x09;javascript:alert(1)",
            "&#106;avascript:alert(1)",
            "&#x6a;avascript:alert(1)",
            "vbscript:msgbox(1)",
            "JaVaScRiPt:alert(1)",
            "data:text/html;base64,PHNjcmlwdD4="
    })
    void 숨기거나_섞어_쓴_위험한_스킴의_링크는_http_https_주소로만_남는다(String href) {
        // when
        ContentSanitizer.Result result = sanitize("<a href=\"" + href + "\">글</a>", LIMIT);

        // then: href가 남았다면 http·https 주소뿐이다(브라우저가 스크립트로 실행할 수 없다)
        for (org.jsoup.nodes.Element link : Jsoup.parseBodyFragment(result.html()).select("a[href]")) {
            assertThat(link.attr("href").toLowerCase()).matches("^https?://.*");
        }
    }

    @Test
    void 문서의_base_태그는_상대_링크_기준_주소를_바꾸지_못한다() {
        // given: 공격자가 base로 상대 링크를 다른 사이트로 돌리려 한다
        org.jsoup.nodes.Document document = Jsoup.parse(
                "<html><head><base href=\"https://evil.example/\"></head><body><a href=\"/x\">글</a></body></html>", BASE);

        // when
        ContentSanitizer.Result result = ContentSanitizer.sanitize(document, LIMIT);

        // then
        assertThat(result.html()).contains("href=\"https://example.com/x\"").doesNotContain("evil.example");
    }

    @Test
    void Readability로_고른_본문에서도_base_태그는_링크_기준_주소를_바꾸지_못한다() {
        // given: Readability는 base 기준으로 링크를 미리 절대 주소로 바꾸므로, 긴 본문으로 그 경로를 태운다
        org.jsoup.nodes.Document document = Jsoup.parse(
                "<html><head><base href=\"https://evil.example/\"></head><body><article>" + ARTICLE_BODY
                        + "<p>자세한 내용은 <a href=\"/x\">설계 문서</a>를 참고한다, 링크는 원래 사이트 기준이어야 한다.</p>"
                        + "</article></body></html>", BASE);

        // when
        ContentSanitizer.Result result = ContentSanitizer.sanitize(document, LIMIT);

        // then
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(result.html()).contains("href=\"https://example.com/x\"").doesNotContain("evil.example");
    }

    @Test
    void 상대_링크는_절대_주소가_되고_모든_링크에_rel이_붙는다() {
        // when
        ContentSanitizer.Result result = sanitize(
                "<a href=\"/other\">상대</a><a href=\"https://a.com/x\" target=\"_blank\" rel=\"opener\">절대</a>", LIMIT);

        // then
        assertThat(result.html()).contains("href=\"https://example.com/other\"");
        assertThat(result.html()).contains("href=\"https://a.com/x\"");
        assertThat(result.html()).doesNotContain("target").doesNotContain("rel=\"opener\"");
        assertThat(Jsoup.parseBodyFragment(result.html()).select("a:not([rel=\"noopener noreferrer\"])")).isEmpty();
        assertThat(Jsoup.parseBodyFragment(result.html()).select("a")).hasSize(2);
    }

    @Test
    void 첫_article이_로고_상자여도_본문_영역을_고른다() {
        // given: 머리말에 로고용 article이 먼저 있고 실제 기사는 뒤 article에 있다(Task 063 AI타임스 구조)
        String page = "<header><article class=\"logo\"><a href=\"/\">로고 상자 문구</a></article>"
                + "<nav><a href=\"/a\">메뉴 하나</a><a href=\"/b\">메뉴 둘</a></nav></header>"
                + "<div id=\"content\"><article>" + ARTICLE_BODY + "</article></div>";

        // when
        ContentSanitizer.Result result = sanitize(page, LIMIT);

        // then
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(result.html()).contains("작업 큐는 저장 요청을 받은 뒤").doesNotContain("로고 상자 문구");
    }

    @Test
    void article이_없어도_메뉴와_댓글은_본문에서_빠진다() {
        // given: article·main 없이 메뉴·본문·댓글·꼬리말이 나란히 있다(Task 063 GeekNews·velog 구조)
        String page = "<nav class=\"menu\"><a href=\"/\">사이트 소개 메뉴</a></nav>"
                + "<div class=\"post\">" + ARTICLE_BODY + "</div>"
                + "<div class=\"comments\"><p>댓글 문구입니다</p></div>"
                + "<footer><p>꼬리말 문구</p></footer>";

        // when
        ContentSanitizer.Result result = sanitize(page, LIMIT);

        // then
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(result.html()).contains("읽기 화면은 정제한 본문을 보여 주고")
                .doesNotContain("사이트 소개 메뉴").doesNotContain("댓글 문구").doesNotContain("꼬리말 문구");
    }

    @Test
    void 본문이_스크립트에만_있는_페이지는_빈_본문이다() {
        // given: 화면을 스크립트로 그리는 페이지(Task 063 조선일보 구조). 보이는 글자는 제목뿐이다
        org.jsoup.nodes.Document document = Jsoup.parse("<html><head><title>기사 제목</title></head><body>"
                + "<div id=\"root\"></div><script>window.content = {\"body\": \"본문은 여기\"};</script></body></html>", BASE);

        // when
        ContentSanitizer.Result result = ContentSanitizer.sanitize(document, LIMIT);

        // then: 제목 한 줄을 본문으로 성공 처리하지 않는다
        assertThat(result.empty()).isTrue();
        assertThat(result.method()).isNotEqualTo(ContentSanitizer.PickMethod.READABILITY);
    }

    @Test
    void 요소가_상한을_넘으면_예외_없이_기존_규칙으로_정제한다() {
        // given: 요소 수 상한(50,000)을 넘는 문서
        StringBuilder body = new StringBuilder("<main><p>메인 문구</p>");
        for (int i = 0; i < 60_000; i++) {
            body.append("<span>x</span>");
        }
        body.append("</main>");

        // when
        ContentSanitizer.Result result = sanitize(body.toString(), LIMIT);

        // then
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.FALLBACK_LIMIT);
        assertThat(result.reason()).isEqualTo("ReadabilityLimitException");
        assertThat(result.html()).contains("메인 문구");
    }

    @Test
    void 정제는_넘겨받은_문서를_바꾸지_않는다() {
        // given: 추출 처리는 정제 뒤에도 같은 문서로 대체 요약을 고른다
        org.jsoup.nodes.Document document = Jsoup.parse("<html><head><base href=\"https://evil.example/\">"
                + "<meta name=\"description\" content=\"설명\"></head><body><nav>메뉴</nav><article>" + ARTICLE_BODY
                + "</article><script>x</script></body></html>", BASE);
        String before = document.outerHtml();

        // when
        ContentSanitizer.Result result = ContentSanitizer.sanitize(document, LIMIT);

        // then: 문서를 고치는 것은 Readability 경로뿐이므로 그 경로를 탔는지 함께 본다
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(document.outerHtml()).isEqualTo(before);
    }

    @Test
    void Readability_결과가_200자_미만이면_기존_규칙으로_되돌린다() {
        // given: 본문 영역은 찾지만 글자가 150자 남짓이다(기준 200자 바로 아래)
        String page = "<main><p>메인 머리 문구</p><article><p>"
                + "짧은 공지입니다, 점검 시간은 새벽 두 시부터 네 시까지이며, 그동안 저장과 요약이 잠시 멈춥니다, "
                + "점검이 끝나면 밀린 작업을 순서대로 처리하니, 다시 저장하지 않으셔도 됩니다, 이용에 참고해 주세요."
                + "</p></article></main>";

        // when
        ContentSanitizer.Result result = sanitize(page, LIMIT);

        // then: 기존 규칙은 첫 article을 고른다
        assertThat(result.method()).isEqualTo(ContentSanitizer.PickMethod.FALLBACK_SHORT);
        assertThat(result.html()).contains("짧은 공지입니다").doesNotContain("메인 머리 문구");
    }

    @Test
    void 짧은_본문은_article_main_body_순서로_되돌려_고른다() {
        // when & then
        ContentSanitizer.Result result = sanitize("<p>머리</p><main><p>메인</p></main><article><p>기사</p></article>", LIMIT);
        assertThat(result.method()).isNotEqualTo(ContentSanitizer.PickMethod.READABILITY);
        assertThat(result.html())
                .contains("기사").doesNotContain("메인").doesNotContain("머리");
        assertThat(sanitize("<p>머리</p><main><p>메인</p></main>", LIMIT).html())
                .contains("메인").doesNotContain("머리");
        assertThat(sanitize("<p>머리</p>", LIMIT).html()).contains("머리");
    }

    @Test
    void 정제_후_글자가_없으면_빈_본문이다() {
        // when & then: 이미지·스크립트·공백(nbsp 포함)뿐
        assertThat(sanitize("<script>x</script><img src=a.png>", LIMIT).empty()).isTrue();
        assertThat(sanitize("<p> &nbsp; </p><br>", LIMIT).empty()).isTrue();
    }

    @Test
    void 상한을_넘으면_자르고_태그를_닫아_상한_이하로_돌려준다() {
        // given: 링크가 많은 긴 본문. 상한 1,000자
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            body.append("<p><a href=\"/p").append(i).append("\">링크 ").append(i).append("</a> &amp; <b>굵게</b></p>");
        }

        // when
        ContentSanitizer.Result result = sanitize(body.toString(), 1_000);

        // then
        assertThat(result.truncated()).isTrue();
        assertThat(result.html().length()).isLessThanOrEqualTo(1_000);
        // 다시 정제해도 같다 = 태그가 모두 닫혀 있다
        org.jsoup.nodes.Document reparsed = Jsoup.parseBodyFragment(result.html());
        reparsed.outputSettings().prettyPrint(false);
        assertThat(reparsed.body().html()).isEqualTo(result.html());
        assertThat(Jsoup.parseBodyFragment(result.html()).select("a:not([rel])")).isEmpty();
    }

    @Test
    void 닫는_태그가_상한보다_길어도_예외_없이_상한_이하로_자른다() {
        // given: 깊게 겹친 인용(닫는 태그만으로 상한을 넘는다)
        String body = "<blockquote>".repeat(84) + "글".repeat(2_000) + "</blockquote>".repeat(84);

        // when
        ContentSanitizer.Result result = sanitize(body, 1_000);

        // then
        assertThat(result.html().length()).isLessThanOrEqualTo(1_000);
    }

    @Test
    void 이모지_중간에서_자르지_않는다() {
        // given: 이모지(서로게이트 쌍) 500개, 홀수 상한
        String body = "<p>" + "\uD83D\uDE00".repeat(500) + "</p>";

        // when
        ContentSanitizer.Result result = sanitize(body, 101);

        // then: 짝 없는 반쪽 문자가 없다
        String html = result.html();
        for (int i = 0; i < html.length(); i++) {
            if (Character.isHighSurrogate(html.charAt(i))) {
                assertThat(i + 1).isLessThan(html.length());
                assertThat(Character.isLowSurrogate(html.charAt(i + 1))).isTrue();
            }
        }
    }

    @Test
    void 잘라낸_앞부분이_공백뿐이면_빈_본문이다() {
        // given: 앞쪽은 공백 문단만, 글자는 상한 뒤에 있다
        String body = "<p>&nbsp;</p>".repeat(300) + "<p>글</p>";

        // when
        ContentSanitizer.Result result = sanitize(body, 100);

        // then
        assertThat(result.empty()).isTrue();
    }

    @Test
    void 상한이_0_이하이면_설정_오류다() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> sanitize("<p>글</p>", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 상한_이하이면_자르지_않는다() {
        assertThat(sanitize("<p>짧은 글</p>", LIMIT).truncated()).isFalse();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "<div hidden>숨긴 지시</div>",
            "<p style=\"display:none\">숨긴 지시</p>",
            "<div style=\"color:red; DISPLAY : none !important\"><p>숨긴 지시</p></div>",
            "<span style=\"visibility:hidden;\">숨긴 지시</span>",
            // Task 072-b: 같은 속성의 다른 표기와 다른 숨김 속성
            "<p style=\"display:/**/none\">숨긴 지시</p>",
            "<p style=\"display:\\6e one\">숨긴 지시</p>",
            "<p style=\"display:none/**/\">숨긴 지시</p>",
            "<p style=\"font-size:0\">숨긴 지시</p>",
            "<p style=\"font-size:0px;color:red\">숨긴 지시</p>",
            "<p style=\"clip:rect(0 0 0 0);position:absolute\">숨긴 지시</p>",
            "<p style=\"clip-path:inset(50%)\">숨긴 지시</p>",
            "<p style=\"height:0;overflow:hidden\">숨긴 지시</p>",
            "<p style=\"position:absolute;left:-9999px\">숨긴 지시</p>",
            "<p style=\"text-indent:-9999px\">숨긴 지시</p>",
            // PR #113 검수: !important 공백, 앞 선언이 이기는 경우, 잘못된 뒤 선언, 닫히지 않은 주석, 이스케이프 뒤 \r\n, 0 표기, inset 여러 값
            "<p style=\"display:none ! important\">숨긴 지시</p>",
            "<p style=\"display:none !important; display:block\">숨긴 지시</p>",
            "<p style=\"display:none; display:엉터리\">숨긴 지시</p>",
            "<p style=\"display:none/*\">숨긴 지시</p>",
            "<p style=\"font-size:.0px\">숨긴 지시</p>",
            "<p style=\"font-size:+0\">숨긴 지시</p>",
            "<p style=\"clip-path:inset(50% 0)\">숨긴 지시</p>",
            "<p style=\"clip-path:inset(0 0 100% 0)\">숨긴 지시</p>",
            "<p style=\"clip-path:inset(+50%)\">숨긴 지시</p>",
            "<p style=\"width:0;overflow-x:hidden\">숨긴 지시</p>",
            "<template><p>숨긴 지시</p></template>",
            "<noscript><p>숨긴 지시</p></noscript>"
    })
    void 숨긴_요소의_글은_짧은_본문과_긴_본문_모두에서_빠진다(String hidden) {
        assertThat(sanitize("<p>보이는 글</p>" + ARTICLE_BODY + hidden, LIMIT).html())
                .contains("보이는 글").doesNotContain("숨긴 지시");
        assertThat(ContentSanitizer.sanitizeHtml("<p>보이는 글</p>" + hidden, BASE, LIMIT).html())
                .contains("보이는 글").doesNotContain("숨긴 지시");
    }

    @Test
    void 접힌_본문과_서서히_나타나는_글은_남긴다() {
        String html = sanitize("<p>글</p><div hidden=\"until-found\"><p>접힌 글</p></div>"
                + "<p style=\"opacity:0\">나타나는 글</p>", LIMIT).html();

        assertThat(html).contains("접힌 글", "나타나는 글");
    }

    @Test
    void 이스케이프_뒤_줄바꿈이_CRLF여도_숨김으로_본다() {
        // given: 표 테스트에 넣으면 줄바꿈에서 줄이 나뉘어 따로 둔다(PR #113 검수)
        String style = "display:\\6e\r\none";

        // when
        boolean hidden = ContentSanitizer.isHidingStyle(style);

        // then
        assertThat(hidden).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "font-size:0.9em",
            "height:0",
            "overflow:hidden",
            "max-height:20em;overflow:hidden",
            "text-indent:-2em",
            "left:-9999px",
            "position:relative;left:-10px",
            "clip-path:inset(10%)",
            "clip-path:inset(10% 20% round 5px)",
            // PR #113 재검수: 이상한 inset 값에도 예외 없이 남긴다
            "clip-path:inset()",
            "clip-path:inset(round)",
            "clip-path:inset(roundround)",
            "clip-path:inset(round 5px)",
            "clip-path:inset(1% 2% 3% 4% 5%)",
            "clip-path:inset(abc)",
            "clip-path:inset(",
            "display:;overflow:;height:",
            "height:0;overflow-x:hidden",
            "display:block"
    })
    void 숨기지_않는_비슷한_스타일의_글은_남긴다(String style) {
        // given: 크기 0만 있거나(넘친 글자는 보임), 조금만 민 위치, 위치 지정 없는 left는 화면에 보인다
        String html = "<p>보이는 글</p><p style=\"" + style + "\">남는 글</p>";

        // when
        String result = ContentSanitizer.sanitizeHtml(html, BASE, LIMIT).html();

        // then
        assertThat(result).contains("남는 글");
    }

    @Test
    void 보이는_글이_적어도_숨긴_글은_되살아나지_않는다() {
        assertThat(sanitize("<p>짧은 글</p><p style=\"display:none\">숨긴 지시</p>", LIMIT).html())
                .isEqualTo("<p>짧은 글</p>");
        assertThat(sanitize("<div style=\"display:none\">" + ARTICLE_BODY + "</div>", LIMIT).empty()).isTrue();
    }

}
