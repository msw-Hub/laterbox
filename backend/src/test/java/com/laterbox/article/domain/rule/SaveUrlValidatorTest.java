package com.laterbox.article.domain.rule;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 저장 주소 동기 검사(FR-02, SSRF-01, Task 035). 웹 페이지가 아닌 주소와 내부 서비스 포트로 가는 주소를 저장 단계에서 막는다.
 */
class SaveUrlValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "ftp://example.com/a",            // http/https가 아닌 스킴
            "file:///etc/passwd",
            "javascript:alert(1)",
            "https://example.com:8080/a",     // 80/443이 아닌 포트
            "http://example.com:22/",
            "http://example.com:443/",        // 스킴과 포트 짝이 어긋남(결정 D4)
            "https://example.com:80/",
            "http://10.0.0.5/",               // 호스트 검사 연결 확인(대역별 판정은 TargetUrlPolicyTest) secret-scan:allow 사설 예시
            "http://localhost/",
            "http://127\u30020\u30020\u30021/",   // 전각 점(시나리오 17). java.net.URI가 호스트를 읽지 못해 막힌다
            "https://user@example.com/a",     // userinfo
            "https://user:pass@example.com/a",
            "example.com/a",                  // 스킴 없음
            "https://exa mple.com/"           // 주소 모양이 아님
    })
    void 허용하지_않는_주소는_INVALID_URL이다(String url) {
        assertThatThrownBy(() -> SaveUrlValidator.validate(url))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_URL));
    }

    @Test
    void 기본_포트는_허용하고_정규화한_주소와_출처를_돌려준다() {
        SaveUrlValidator.ValidUrl result = SaveUrlValidator.validate("HTTPS://Blog.Example.com:443/a?utm_source=x#top");

        assertThat(result.normalizedUrl()).isEqualTo("https://blog.example.com/a");
        assertThat(result.source()).isEqualTo("blog.example.com");
        assertThat(SaveUrlValidator.validate("http://example.com:80/").normalizedUrl()).isEqualTo("http://example.com/");
    }

    @Test
    void 정규화한_주소_2000자는_받고_2001자는_거절한다() {
        String prefix = "https://example.com/";
        String exact = prefix + "a".repeat(SaveUrlValidator.MAX_NORMALIZED_LENGTH - prefix.length());

        assertThat(SaveUrlValidator.validate(exact).normalizedUrl()).hasSize(2000);
        assertThatThrownBy(() -> SaveUrlValidator.validate(exact + "a")).isInstanceOf(BusinessException.class);
        // 추적용 값은 정규화에서 빠지므로 원래 주소가 2,000자를 넘어도 저장된다
        assertThat(SaveUrlValidator.validate(exact + "?utm_source=x").normalizedUrl()).hasSize(2000);
    }
}
