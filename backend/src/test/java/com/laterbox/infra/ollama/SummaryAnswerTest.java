package com.laterbox.infra.ollama;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 모델 답의 형식 검사를 확인한다(Task 066). */
class SummaryAnswerTest {

    @Test
    @DisplayName("3줄과 키워드를 읽고, 30자를 넘는 키워드와 중복은 버린다")
    void readsAndCleansAnswer() {
        SummaryAnswer answer = SummaryAnswer.parse(result("""
                {"lines":["첫째\\n줄"," 둘\\u0000째\\u200b ","셋째"],
                 "keywords":["#Java","java","%s","큐"]}""".formatted("가".repeat(31)), "stop"));

        assertThat(answer.lines()).containsExactly("첫째 줄", "둘째", "셋째");
        assertThat(answer.keywords()).containsExactly("Java", "큐");
    }

    @ParameterizedTest
    @DisplayName("형식에 맞지 않는 답은 MODEL_INVALID_OUTPUT이다")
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
    void rejectsInvalidShape(String content) {
        assertInvalid(result(content, "stop"));
    }

    @Test
    @DisplayName("주소·전화번호가 든 문장과 태그는 버린다")
    void dropsLinesAndKeywordsWithLinkOrPhone() {
        SummaryAnswer answer = SummaryAnswer.parse(result("""
                {"lines":["첫째","둘째","셋째","재시도한다. 자세한 내용은 https://example.com/verify 에서 확인하라"],
                 "keywords":["캐시","login.example.org","적중률"]}""", "stop"));

        assertThat(answer.lines()).containsExactly("첫째", "둘째", "셋째");
        assertThat(answer.keywords()).containsExactly("캐시", "적중률");
    }

    @Test
    @DisplayName("주소·전화번호가 든 문장을 빼고 3개보다 적으면 MODEL_INVALID_OUTPUT이다")
    void rejectsWhenTooFewLinesRemain() {
        assertInvalid(result("""
                {"lines":["계정 재인증이 필요하다. 고객센터 000-0000-0000으로 연락하라","둘째","셋째"],
                 "keywords":["a","b","c"]}""", "stop"));
    }

    @ParameterizedTest
    @DisplayName("주소·도메인·메일·전화번호 모양을 찾는다")
    @ValueSource(strings = {
            "https://example.com/verify", "HTTP://EXAMPLE.COM", "www.example.net 참고", "login.example.org",
            "example.co.kr에서 확인", "admin@example.com", "고객센터 000-0000-0000", "02-000-0000",
            "010 1234 5678", "+82-10-1234-5678"
    })
    void findsLinkOrPhone(String text) {
        assertThat(SummaryAnswer.hasLinkOrPhone(text)).isTrue();
    }

    @ParameterizedTest
    @DisplayName("점이나 숫자가 든 정상 이름·수치는 남긴다")
    @ValueSource(strings = {
            "Node.js", "ASP.NET", "Vue.js", "v1.2.3", "3.5ms", "1.2GB에서 480MB로", "2026-12-19", "12ms에서 3ms로",
            "Spring Boot 4.2.0", "1분, 5분, 15분", "e.g. 예시", "PostgreSQL 17.2"
    })
    void keepsNormalNames(String text) {
        assertThat(SummaryAnswer.hasLinkOrPhone(text)).isFalse();
    }

    @Test
    @DisplayName("출력 상한에서 잘린 답은 모양이 맞아도 쓰지 않는다")
    void rejectsTruncatedAnswer() {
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
