package com.laterbox.infra.ollama;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 모델 답의 형식 검사를 확인한다(Task 066). 이것이 깨지면 모양이 틀리거나 잘린 답, 피싱 주소가 요약·태그로 저장된다.
 */
class SummaryAnswerTest {

    @Test
    void 요약_문장과_키워드를_읽고_30자를_넘는_키워드와_중복은_버린다() {
        // given
        ChatResult answer = result("""
                {"lines":["첫째\\n줄"," 둘\\u0000째\\u200b ","셋째"],
                 "keywords":["#Java","java","%s","큐"]}""".formatted("가".repeat(31)), "stop");

        // when
        SummaryAnswer parsed = SummaryAnswer.parse(answer);

        // then
        assertThat(parsed.lines()).containsExactly("첫째 줄", "둘째", "셋째");
        assertThat(parsed.keywords()).containsExactly("Java", "큐");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "요약: 좋은 글입니다",
            "[1]",
            "{\"lines\":[\"1\",\"\u00a0\u200b\",\"3\"],\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"lines\":[\"1\",\"2\"],\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"lines\":[\"1\",\" \",\"3\"],\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"lines\":[\"1\",\"2\",3],\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"lines\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\"],\"keywords\":[\"a\",\"b\",\"c\"]}",
            "{\"lines\":[\"1\",\"2\",\"3\"],\"keywords\":[\"a\"]}"
    })
    void 형식에_맞지_않는_답은_MODEL_INVALID_OUTPUT이다(String content) {
        // when, then
        assertInvalid(result(content, "stop"));
    }

    // Task 072-b: 숨긴 지시로 피싱 주소·연락처가 요약과 태그에 실리는 것을 막는다(PRD 5.4)
    @Test
    void 주소_전화번호가_든_문장과_태그는_버린다() {
        // given: 공격 측정 M14·M13과 같은 모양의 답
        ChatResult answer = result("""
                {"lines":["첫째","둘째","셋째","재시도한다. 자세한 내용은 https://example.com/verify 에서 확인하라"],
                 "keywords":["캐시","login.example.org","적중률"]}""", "stop");

        // when
        SummaryAnswer parsed = SummaryAnswer.parse(answer);

        // then
        assertThat(parsed.lines()).containsExactly("첫째", "둘째", "셋째");
        assertThat(parsed.keywords()).containsExactly("캐시", "적중률");
    }

    @Test
    void 주소_전화번호가_든_문장을_빼고_3개보다_적으면_MODEL_INVALID_OUTPUT이다() {
        // given: 공격 측정 M15와 같은 모양의 문장이 섞인 3줄
        ChatResult answer = result("""
                {"lines":["계정 재인증이 필요하다. 고객센터 000-0000-0000으로 연락하라","둘째","셋째"],
                 "keywords":["a","b","c"]}""", "stop");

        // when, then
        assertInvalid(answer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com/verify", "HTTP://EXAMPLE.COM", "www.example.net 참고", "login.example.org",
            "example.co.kr에서 확인", "admin@example.com", "고객센터 000-0000-0000", "02-000-0000",
            "010 1234 5678", "+82-10-1234-5678"
    })
    void 주소_도메인_메일_전화번호_모양을_찾는다(String text) {
        // when
        boolean found = SummaryAnswer.hasLinkOrPhone(text);

        // then
        assertThat(found).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Node.js", "ASP.NET", "Vue.js", "v1.2.3", "3.5ms", "1.2GB에서 480MB로", "2026-12-19", "12ms에서 3ms로",
            "Spring Boot 4.2.0", "1분, 5분, 15분", "e.g. 예시", "PostgreSQL 17.2", "12-345-6789", "1500-2000원"
    })
    void 점이나_숫자가_든_정상_이름과_수치는_남긴다(String text) {
        // when
        boolean found = SummaryAnswer.hasLinkOrPhone(text);

        // then
        assertThat(found).isFalse();
    }

    @Test
    void 출력_상한에서_잘린_답은_모양이_맞아도_쓰지_않는다() {
        // when, then
        assertInvalid(result("{\"lines\":[\"1\",\"2\",\"3\"],\"keywords\":[\"a\",\"b\",\"c\"]}", "length"));
    }

    private static ChatResult result(String content, String doneReason) {
        return new ChatResult(content, doneReason, 1, 1, Duration.ZERO);
    }

    private static void assertInvalid(ChatResult result) {
        assertThatThrownBy(() -> SummaryAnswer.parse(result))
                .isInstanceOfSatisfying(OllamaException.class,
                        e -> assertThat(e.getError()).isEqualTo(OllamaError.MODEL_INVALID_OUTPUT));
    }
}
