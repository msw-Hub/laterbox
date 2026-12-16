package com.laterbox.article.domain.rule;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 본문 정제(Task 056). 막는 사고: 수집한 페이지의 스크립트·위험 링크가 그대로 저장돼 화면에서 실행되는 것(XSS),
 * 상한을 넘은 본문이 저장되거나 잘린 태그가 화면을 깨뜨리는 것.
 */
class ContentSanitizerTest {

    private static final String BASE = "https://example.com/post/1";
    private static final int LIMIT = 200_000;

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
            "<p>글</p><video src=x></video><audio src=x></audio>         | src="
    })
    void 위험한_요소와_속성은_결과에_남지_않는다(String bodyHtml, String forbidden) {
        // when
        ContentSanitizer.Result result = sanitize(bodyHtml, LIMIT);

        // then
        assertThat(result.html().toLowerCase()).doesNotContain(forbidden.strip());
        assertThat(result.empty()).isFalse();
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
    void 본문은_article_main_body_순서로_고른다() {
        // when & then
        assertThat(sanitize("<p>머리</p><main><p>메인</p></main><article><p>기사</p></article>", LIMIT).html())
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
    void 상한_이하이면_자르지_않는다() {
        assertThat(sanitize("<p>짧은 글</p>", LIMIT).truncated()).isFalse();
    }
}
