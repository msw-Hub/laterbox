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
