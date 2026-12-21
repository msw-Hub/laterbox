package com.laterbox.support;

import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.ArrayList;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 화면처럼 GET /api/auth/csrf로 받은 진짜 토큰을 쿠키와 X-XSRF-TOKEN 헤더에 담는다.
 * 왜 spring-security-test의 csrf()를 쓰지 않는가: csrf()는 처음 쓰일 때 함께 쓰는 컨텍스트의 CSRF 저장소를
 * 세션 기반 테스트용으로 바꿔 두어, 그 뒤 테스트가 실제 쿠키 방식을 확인하지 못하게 된다(Task 028에서 발견).
 */
public final class CsrfSupport {

    private static final String COOKIE_NAME = "XSRF-TOKEN";
    private static final String HEADER_NAME = "X-XSRF-TOKEN";

    private CsrfSupport() {
    }

    /** 맞는 토큰을 담는다. */
    public static RequestPostProcessor validToken(MockMvc mockMvc) throws Exception {
        String token = issueToken(mockMvc);
        return withToken(token, token);
    }

    /** 쿠키와 다른 틀린 토큰을 헤더에 담는다. */
    public static RequestPostProcessor invalidToken(MockMvc mockMvc) throws Exception {
        return withToken(issueToken(mockMvc), "wrong-token");
    }

    // 토큰 쿠키를 새로 받는다
    private static String issueToken(MockMvc mockMvc) throws Exception {
        Cookie cookie = mockMvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie(COOKIE_NAME);
        if (cookie == null) {
            throw new IllegalStateException("XSRF-TOKEN 쿠키를 받지 못했습니다");
        }
        return cookie.getValue();
    }

    // 요청에 이미 있는 쿠키(SESSION 등)는 두고 토큰 쿠키와 헤더를 더한다
    private static RequestPostProcessor withToken(String cookieValue, String headerValue) {
        return new RequestPostProcessor() {
            @Override
            public MockHttpServletRequest postProcessRequest(MockHttpServletRequest request) {
                List<Cookie> cookies = new ArrayList<>();
                if (request.getCookies() != null) {
                    for (Cookie cookie : request.getCookies()) {
                        cookies.add(cookie);
                    }
                }
                cookies.add(new Cookie(COOKIE_NAME, cookieValue));
                request.setCookies(cookies.toArray(new Cookie[0]));
                request.addHeader(HEADER_NAME, headerValue);
                return request;
            }
        };
    }
}
