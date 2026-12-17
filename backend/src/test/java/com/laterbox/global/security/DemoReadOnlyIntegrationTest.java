package com.laterbox.global.security;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 누구나 들어올 수 있는 데모 계정으로 데이터를 바꾸는 사고를 막는다(PRD SEC-05, 2장).
 * 아직 없는 변경 API 주소도 넣어, 앞으로 생길 API에 따로 손대지 않아도 막히는지 본다.
 */
class DemoReadOnlyIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    // 변경 API 목록. 새 변경 API를 만들면 여기에 한 줄 더한다(testing.md 3절)
    @ParameterizedTest
    @CsvSource({
            "POST,   /api/articles",
            "PATCH,  /api/articles/1/read",
            "DELETE, /api/articles/1",
            "PUT,    /api/articles/1/content",
            "PUT,    /api/anything"
    })
    void 데모_세션의_변경_요청은_403_DEMO_READ_ONLY다(String method, String path) throws Exception {
        // given
        Cookie demo = loginAsDemo();

        // when, then
        mockMvc.perform(request(HttpMethod.valueOf(method), path).with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).cookie(demo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("DEMO_READ_ONLY"));
    }

    @ParameterizedTest
    @CsvSource({
            "POST, /api/articles",
            "PUT,  /api/articles/1/content"
    })
    void 변경_요청의_검사_순서는_CSRF_Origin_다음_로그인_다음_데모다(String method, String path) throws Exception {
        // given
        Cookie demo = loginAsDemo();
        HttpMethod httpMethod = HttpMethod.valueOf(method);

        // when, then: 로그인하지 않았으면 데모 검사 전에 401이다
        mockMvc.perform(request(httpMethod, path).with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN))
                .andExpect(status().isUnauthorized());

        // when, then: 데모라도 토큰이나 출처가 어긋나면 DEMO_READ_ONLY보다 CSRF_INVALID가 먼저다
        mockMvc.perform(request(httpMethod, path).header("Origin", ORIGIN).cookie(demo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
        mockMvc.perform(request(httpMethod, path).with(CsrfSupport.validToken(mockMvc)).header("Origin", "https://evil.example").cookie(demo))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
    }

    @Test
    void 데모도_읽기와_로그아웃은_되고_회원의_변경_요청은_막히지_않는다() throws Exception {
        // given
        Cookie demo = loginAsDemo();
        Cookie member = loginAsMember();

        // when, then: 데모의 읽기와 로그아웃
        mockMvc.perform(get("/api/auth/me").cookie(demo)).andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/logout").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).cookie(demo))
                .andExpect(status().isOk());

        // when, then: 회원은 권한 검사를 지나 다음 단계(본문이 없어 400)까지 간다. 403이 아니어야 한다
        mockMvc.perform(post("/api/articles").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).cookie(member))
                .andExpect(status().isBadRequest());
    }

    private Cookie loginAsDemo() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/demo").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN))
                .andExpect(status().isOk())
                .andReturn();
        return lastSessionCookie(result);
    }

    private Cookie loginAsMember() throws Exception {
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return lastSessionCookie(result);
    }

    // 한 응답에 SESSION 쿠키가 둘 올 수 있어 브라우저처럼 마지막 것을 쓴다
    private Cookie lastSessionCookie(MvcResult result) {
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }
}
