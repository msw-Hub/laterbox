package com.laterbox.global.security;

import com.laterbox.support.IntegrationTestSupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 보안 헤더(CSP)가 빠져 정제에 구멍이 났을 때 외부 글 속 스크립트가 그대로 실행되는 사고를 막는다(PRD 5.3, SEC-11).
 * 성공 응답만이 아니라 보안 필터가 거절한 401 응답과 관리 포트 응답에도 붙는지 본다.
 */
class SecurityHeaderIntegrationTest extends IntegrationTestSupport {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AdminPort adminPort;

    @ParameterizedTest
    @CsvSource({
            "PUBLIC, /api/auth/csrf,      200", // 공개 포트 성공 응답
            "PUBLIC, /api/articles,       401", // 로그인하지 않아 보안 필터가 거절한 응답
            "ADMIN,  /internal/auth/csrf, 200"  // 관리 포트 응답
    })
    void 공개_포트와_관리_포트의_응답에_CSP_헤더가_붙는다(String port, String path, int expectedStatus) throws Exception {
        // given
        MockHttpServletRequestBuilder request = get(path);
        if (port.equals("ADMIN")) {
            int adminPortNumber = adminPort.actualPort();
            // 포트 판단은 받은 쪽 포트(localPort)로 하므로 관리 포트로 들어온 것처럼 만든다
            request.with(servletRequest -> {
                servletRequest.setLocalPort(adminPortNumber);
                servletRequest.setServerPort(adminPortNumber);
                return servletRequest;
            });
        }

        // when
        MvcResult result = mockMvc.perform(request).andReturn();

        // then
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        assertThat(result.getResponse().getHeader("Content-Security-Policy")).isEqualTo(
                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; "
                        + "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
    }
}
