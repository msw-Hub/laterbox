package com.laterbox.user.domain.rule;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BCrypt가 72바이트 뒤를 버려, 앞부분만 같은 다른 비밀번호로도 로그인되는 사고를 막는다(SEC-01).
 */
class PasswordRuleTest {

    @ParameterizedTest
    @CsvSource({
            "a, 72, true",   // 영문 72자 = 72바이트
            "a, 73, false",  // 영문 73자 = 73바이트
            "가, 24, true",  // 한글 24자 = 72바이트
            "가, 25, false"  // 한글 25자 = 75바이트
    })
    void UTF8_72바이트를_넘는_비밀번호는_거절한다(String letter, int count, boolean expected) {
        // given
        String password = letter.repeat(count);

        // when
        boolean result = PasswordRule.fitsBcrypt(password);

        // then
        assertThat(result).isEqualTo(expected);
    }
}
