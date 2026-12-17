package com.laterbox.article.domain.rule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * 붙여넣은 본문 만들기(PRD FR-18, docs/API.md 22번). 막는 사고: 클립보드에 심은 악성 HTML이 저장돼 실행되는 것(XSS),
 * 링크가 공격자 주소로 바뀌는 것, 문단이 붙거나 글 전체가 굵게 저장되는 것, 텍스트가 HTML로 해석되는 것,
 * 깊은 중첩·큰 입력으로 서버가 멈추거나 500이 나는 것.
 */
class ManualContentBuilderTest {

    private static final String URL = "https://blog.example.com/posts/a";
    private static final int MAX = 200_000;

    private ManualContentBuilder.Built build(String text, String html) {
        return ManualContentBuilder.build(text, html, URL, MAX);
    }

    @Test
    void 붙여넣은_HTML의_스크립트_이벤트_위험한_링크_이미지_프레임은_남지_않는다() {
        // given
        String html = "<p onclick=\"x()\">안녕</p><script>alert(1)</script><img src=x onerror=alert(1)>"
                + "<a href=\"javascript:alert(1)\">링크</a><iframe src=\"https://evil.test\"></iframe>";

        // when
        ManualContentBuilder.Built built = build("안녕", html);

        // then
        assertThat(built.usedHtml()).isTrue();
        assertThat(built.html()).contains("안녕")
                .doesNotContain("script", "onclick", "onerror", "javascript", "iframe", "<img");
    }

    @Test
    void base가_있어도_상대_링크는_글의_원래_주소_기준이다() {
        // given
        String html = "<base href=\"https://evil.test/\"><p><a href=\"/next\">다음</a> <a href=\"rel\">상대</a></p>";

        // when
        String result = build("다음", html).html();

        // then
        assertThat(result).contains("href=\"https://blog.example.com/next\"")
                .contains("href=\"https://blog.example.com/posts/rel\"")
                .doesNotContain("evil.test", "<base");
    }

    @Test
    void 블록이_없는_div는_문단이_되고_블록을_품은_div는_빈_문단을_만들지_않는다() {
        // given
        String html = "<div><div>첫째</div><div>둘째</div></div><div>셋째</div>";

        // when
        String result = build("x", html).html();

        // then
        assertThat(result).isEqualTo("<p>첫째</p><p>둘째</p><p>셋째</p>");
    }

    @Test
    void GoogleDocs_감싸는_b만_벗기고_일반_b는_남긴다() {
        // given
        String html = "<b id=\"docs-internal-guid-1234\"><p>본문</p><p>두번째 <b>강조</b></p></b>";

        // when
        String result = build("x", html).html();

        // then
        assertThat(result).doesNotContain("docs-internal").contains("<b>강조</b>");
        assertThat(result).doesNotContain("<b><p>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "   ", "<p>&nbsp;</p>", "<img src=x>"})
    void HTML이_정제_후_비면_텍스트를_쓴다(String html) {
        // when
        ManualContentBuilder.Built built = build("텍스트 본문", html);

        // then
        assertThat(built.usedHtml()).isFalse();
        assertThat(built.html()).isEqualTo("<p>텍스트 본문</p>");
    }

    @Test
    void 텍스트는_HTML로_해석되지_않고_글자로_저장된다() {
        // when
        String result = build("<script>alert(1)</script> & <b>굵게</b>", null).html();

        // then
        assertThat(result).isEqualTo("<p>&lt;script&gt;alert(1)&lt;/script&gt; &amp; &lt;b&gt;굵게&lt;/b&gt;</p>");
    }

    @Test
    void 텍스트는_빈_줄로_문단을_나누고_줄바꿈은_br이다() {
        // when: 윈도 줄바꿈, 공백만 있는 빈 줄, 맨 앞뒤 빈 줄
        String result = build("\r\n첫 줄\r\n둘째 줄\r\n  \r\n\r\n다음 문단\r\n", null).html();

        // then
        assertThat(result).isEqualTo("<p>첫 줄<br>둘째 줄</p><p>다음 문단</p>");
    }

    @Test
    void 전각_공백과_NBSP뿐인_텍스트는_빈_본문이다() {
        assertThat(build("\u00A0\u3000 \u00A0", null).html()).isEmpty();
    }

    @Test
    void 정제_후_상한을_넘으면_잘라_저장하고_태그는_닫혀_있다() {
        // given: 문단 하나가 상한을 크게 넘는다
        String html = "<p>" + "가".repeat(300_000) + "</p><p>뒤</p>";

        // when
        ManualContentBuilder.Built built = build("x", html);

        // then
        assertThat(built.truncated()).isTrue();
        assertThat(built.html().length()).isLessThanOrEqualTo(MAX);
        assertThat(built.html()).startsWith("<p>").endsWith("</p>");
    }

    @Test
    void 입력의_NUL은_제거된다() {
        assertThat(build("가\u0000나", null).html()).isEqualTo("<p>가나</p>");
        assertThat(build("x", "<p>다\u0000라</p>").html()).isEqualTo("<p>다라</p>");
    }

    @Test
    void 아주_깊은_중첩도_예외_없이_본문이_만들어진다() {
        // given
        String html = "<div>".repeat(600) + "깊은 글" + "</div>".repeat(600);

        // when
        ManualContentBuilder.Built built = build("대체 텍스트", html);

        // then: 어느 경로든 글자가 남는다
        assertThat(built.html()).isNotEmpty();
    }

    @Test
    void 형제_div_십만_개도_제때_처리된다() {
        // given
        String html = "<div>줄</div>".repeat(100_000);

        // when, then: 오래 걸리면 서버 스레드가 묶이는 사고
        ManualContentBuilder.Built built = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> build("x", html));
        assertThat(built.html()).startsWith("<p>줄</p>");
        assertThat(built.truncated()).isTrue();
    }
}
