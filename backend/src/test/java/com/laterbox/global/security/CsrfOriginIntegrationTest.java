package com.laterbox.global.security;

import com.laterbox.support.IntegrationTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 다른 사이트가 사용자의 로그인 쿠키로 변경 요청을 보내는 사고(CSRF)를 막는다(PRD SEC-04).
 * 토큰과 Origin 중 하나라도 어긋나면 로그인 전이든 후든 403 CSRF_INVALID다(docs/API.md 1.5 검사 순서 ①).
 */
class CsrfOriginIntegrationTest extends IntegrationTestSupport {

    private static final String ALLOWED = "http://localhost:8080"; // application.yaml 기본 허용 출처

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @CsvSource({
            "NONE,    http://localhost:8080", // 토큰 없음
            "INVALID, http://localhost:8080", // 틀린 토큰
            "VALID,   https://evil.example",  // 허용되지 않은 출처
            "VALID,   ''"                     // Origin 없음
    })
    void 토큰이나_Origin이_어긋난_변경_요청은_403_CSRF_INVALID다(String token, String origin) throws Exception {
        // given
        MockHttpServletRequestBuilder request = post("/api/auth/demo");
        if (token.equals("VALID")) {
            request.with(csrf());
        }
        if (token.equals("INVALID")) {
            request.with(csrf().useInvalidToken());
        }
        if (!origin.isEmpty()) {
            request.header("Origin", origin);
        }

        // when
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"))
                .andReturn();

        // then: 거절된 요청으로는 로그인되지 않는다
        assertThat(result.getResponse().getCookie("SESSION")).isNull();
    }

    @Test
    void 로그인이_필요한_변경_요청도_로그인_전에는_401보다_CSRF_INVALID가_먼저다() throws Exception {
        // given: 로그인하지 않았고 토큰도 Origin도 없다

        // when, then
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
    }

    @Test
    void 화면처럼_쿠키의_토큰을_헤더에_담아_보내면_통과한다() throws Exception {
        // given: 첫 화면처럼 토큰 쿠키를 받는다
        MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie tokenCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(tokenCookie).isNotNull();

        // when, then
        mockMvc.perform(post("/api/auth/demo")
                        .cookie(new Cookie("XSRF-TOKEN", tokenCookie.getValue()))
                        .header("X-XSRF-TOKEN", tokenCookie.getValue())
                        .header("Origin", ALLOWED))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("DEMO"));
    }
}
