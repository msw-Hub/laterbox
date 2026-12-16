package com.laterbox.article.domain.rule;

import com.laterbox.article.domain.enums.FallbackType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 대체 요약 선택 규칙(Task 057). 막는 사고: 공백뿐인 meta를 요약으로 쓰는 것, 발췌에 태그가 섞이는 것,
 * 500자를 넘기는 것, 요약이 없을 때 빈 문자열을 저장하는 것.
 */
class FallbackSummaryPickerTest {

    private static Document doc(String head) {
        return Jsoup.parse("<html><head>" + head + "</head><body></body></html>");
    }

    @Test
    void meta_description을_앞뒤_공백을_지워_우선_쓴다() {
        Document d = doc("<meta name=\"description\" content=\"  소개  \">"
                + "<meta property=\"og:description\" content=\"og\">");
        FallbackSummaryPicker.Result r = FallbackSummaryPicker.pick(d, "<p>본문</p>");
        assertThat(r.type()).isEqualTo(FallbackType.META_DESCRIPTION);
        assertThat(r.summary()).isEqualTo("소개");
    }

    @Test
    void description이_없으면_og_description을_쓴다() {
        Document d = doc("<meta property=\"og:description\" content=\"og 소개\">");
        FallbackSummaryPicker.Result r = FallbackSummaryPicker.pick(d, "<p>본문</p>");
        assertThat(r.type()).isEqualTo(FallbackType.META_DESCRIPTION);
        assertThat(r.summary()).isEqualTo("og 소개");
    }

    @Test
    void 둘_다_공백이면_본문_앞_세_문단을_태그_없이_줄바꿈으로_잇는다() {
        Document d = doc("<meta name=\"description\" content=\"   \">"
                + "<meta property=\"og:description\" content=\"&nbsp;\">");
        String html = "<h1>제목</h1><p> </p><p>하나 <strong>굵게</strong></p><p>둘</p><p>셋</p><p>넷</p>";
        FallbackSummaryPicker.Result r = FallbackSummaryPicker.pick(d, html);
        assertThat(r.type()).isEqualTo(FallbackType.EXCERPT);
        assertThat(r.summary()).isEqualTo("하나 굵게\n둘\n셋");
    }

    @Test
    void 긴_요약은_500자에서_자르고_이모지_중간은_자르지_않는다() {
        String longMeta = "가".repeat(499) + "😀" + "나".repeat(10); // 500번째 자리가 서로게이트 쌍의 앞 절반
        FallbackSummaryPicker.Result r = FallbackSummaryPicker.pick(
                doc("<meta name=\"description\" content=\"" + longMeta + "\">"), "");
        assertThat(r.summary()).isEqualTo("가".repeat(499));

        FallbackSummaryPicker.Result excerpt = FallbackSummaryPicker.pick(doc(""), "<p>" + "나".repeat(700) + "</p>");
        assertThat(excerpt.summary()).hasSize(500);
    }

    @Test
    void 둘_다_없으면_NONE이고_요약은_null이다() {
        FallbackSummaryPicker.Result r = FallbackSummaryPicker.pick(doc(""), "<h2>제목만</h2><ul><li>목록</li></ul>");
        assertThat(r.type()).isEqualTo(FallbackType.NONE);
        assertThat(r.summary()).isNull();
    }
}
