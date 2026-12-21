package com.laterbox.global.error;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인에 실패했을 때 입력한 비밀번호나 주소의 쿼리 값이 로그에 남는 사고를 막는다(SEC-08, ROADMAP Task 028 완료 기준).
 */
@ExtendWith(OutputCaptureExtension.class)
class SensitiveLogIntegrationTest extends IntegrationTestSupport {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 로그인_실패_로그에_비밀번호와_쿼리_값이_남지_않는다(CapturedOutput output) throws Exception {
        // given: 로그에서 찾기 쉬운 값을 비밀번호와 쿼리에 넣는다
        String password = "Pw-Not-In-Log-7Q2x";
        String queryValue = "Query-Not-In-Log-9Z4k";
        String body = "{\"username\":\"nobody-log\",\"password\":\"" + password + "\"}";

        // when
        mockMvc.perform(post("/api/auth/login?token=" + queryValue)
                        .with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", "http://localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        // then: 실패 로그는 남되 값은 없다
        assertThat(output).contains("INVALID_CREDENTIALS");
        assertThat(output).doesNotContain(password).doesNotContain(queryValue);
    }
}
