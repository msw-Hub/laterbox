package com.laterbox.article.domain.rule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 주소 정규화(PRD 6.1, Task 031 확정 시나리오 정규화 1~4). 같은 글이 두 번 저장되거나, 다른 글이 하나로 합쳐지는 사고를 막는다.
 * 2,000자 제한(시나리오 5)은 저장 요청 검사(Task 035)에서 본다.
 */
class UrlNormalizerTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // 1. 스킴·호스트만 소문자, 경로 대소문자는 그대로
            "HTTPS://Example.COM/Path/A | https://example.com/Path/A",
            // 2. 기본 포트 제거, 기본이 아닌 포트는 남김
            "https://example.com:443/a | https://example.com/a",
            "http://example.com:80/a | http://example.com/a",
            "https://example.com:8443/a | https://example.com:8443/a",
            "http://example.com:443/a | http://example.com:443/a",
            // 3. 프래그먼트 제거
            "https://example.com/a#section | https://example.com/a",
            // 4. 추적용 값만 제거하고 나머지는 순서 그대로
            "https://example.com/a?utm_source=x&b=2&fbclid=y&a=1&gclid=z | https://example.com/a?b=2&a=1",
            "https://example.com/a?utm_source=x&utm_medium=y | https://example.com/a",
            "https://example.com/a?notutm_x=1&utm=2&flag | https://example.com/a?notutm_x=1&utm=2&flag",
            "https://example.com/a?b=2&b=1 | https://example.com/a?b=2&b=1",
            // 인코딩은 그대로 둔다. 풀면 다른 글이 같은 주소가 될 수 있다
            "https://example.com/a%2Fb?q=%ED%95%9C | https://example.com/a%2Fb?q=%ED%95%9C",
            "  https://example.com/a  | https://example.com/a",
            // 웹 표준이 같은 주소로 보는 변환(개발자 결정 2026-12-16, PR #55 검수)
            "https://example.com/a?a=1& | https://example.com/a?a=1",
            "https://example.com/a?a=1&&b=2 | https://example.com/a?a=1&b=2",
            "https://example.com/a?utm_source=x&& | https://example.com/a",
            "https://example.com | https://example.com/",
            "https://example.com?a=1 | https://example.com/?a=1",
            "https://example.com/a/ | https://example.com/a/",
            "https://example.com/%ed%95%9c?q=%ed%95%9c | https://example.com/%ED%95%9C?q=%ED%95%9C"
    })
    void 같은_글을_가리키는_주소를_한_모양으로_맞춘다(String input, String expected) {
        assertThat(UrlNormalizer.normalize(input)).isEqualTo(expected);
    }

    @Test
    void 정규화한_주소는_다시_정규화해도_같다() {
        String once = UrlNormalizer.normalize("HTTPS://Example.COM:443/a?utm_source=x&b=2#top");
        assertThat(UrlNormalizer.normalize(once)).isEqualTo(once);
    }

    @ParameterizedTest
    @ValueSource(strings = {"example.com/a", "/a/b", "https://", "https://exa mple.com/", "not a url"})
    void 주소_모양이_아니면_거절한다(String input) {
        assertThatThrownBy(() -> UrlNormalizer.normalize(input)).isInstanceOf(IllegalArgumentException.class);
    }
}
