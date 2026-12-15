package com.laterbox.global.common;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 로그에 남긴 URL로 토큰이나 주소 속 비밀번호가 새는 사고를 막는다(SEC-08).
 */
class LogMaskingTest {

    @ParameterizedTest
    @CsvSource({
            "https://example.com/a?token=abc,              https://example.com/a?***",
            "https://example.com/a?token=abc#top,          https://example.com/a?***",
            "https://example.com/a#token=abc,              https://example.com/a",
            "https://user:pw@example.com/a,                https://***@example.com/a",
            "https://user:pw@example.com,                  https://***@example.com",
            "https://user:p@ss@example.com/a?x=1,          https://***@example.com/a?***", // secret-scan:allow
            "//user:pw@example.com/a,                      //***@example.com/a", // secret-scan:allow
            "https://example.com/a/b@c,                    https://example.com/a/b@c",
            "/api/auth/login?password=secret,              /api/auth/login?***",
            "https://example.com/plain,                    https://example.com/plain"
    })
    void URL의_쿼리와_주소_속_인증_정보를_가린다(String url, String expected) {
        // given
        // when
        String masked = LogMasking.maskUrl(url);

        // then
        assertThat(masked).isEqualTo(expected);
    }
}
