package com.laterbox.infra.ollama;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 응답 형식에 키워드 길이 제한이 다시 들어가 모델이 긴 이름을 30자에서 잘라 내고,
 * 잘린 태그가 저장되는 사고를 막는다(Task 072. PRD 6.3은 30자 초과를 저장하지 않는다).
 */
class SummarySchemaTest {

    @Test
    @SuppressWarnings("unchecked")
    void 키워드_길이는_응답_형식이_아니라_답을_검증할_때_거른다() {
        // given
        Map<String, Object> properties = (Map<String, Object>) SummarySchema.SCHEMA.get("properties");
        Map<String, Object> keywords = (Map<String, Object>) properties.get("keywords");

        // when
        Map<String, Object> items = (Map<String, Object>) keywords.get("items");

        // then
        assertThat(items).containsEntry("type", "string").doesNotContainKey("maxLength");
    }
}
