package com.laterbox.user.controller;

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
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인·세션 사고를 막는다: 계정 존재나 상태가 응답으로 드러나는 것, 승인되지 않은 계정의 로그인,
 * 세션 고정 공격, 로그아웃 뒤 세션 재사용, 쓰는 동안 로그인이 풀리거나 안 쓰는데도 계속 유지되는 것 (PRD SEC-01, SEC-03, SEC-10, 2장).
 */
class AuthIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "member-pass-1234";
    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final long DAY_MILLIS = Duration.ofDays(1).toMillis();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    Environment environment;

    @Test
    void 승인된_회원은_로그인되고_세션_쿠키에_보안_속성과_수명이_붙는다() throws Exception {
        // given
        String username = createUser(UserStatus.APPROVED, PASSWORD);

        // when
        MvcResult result = login(username, PASSWORD, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.role").value("MEMBER"))
                .andExpect(jsonPath("$.data.dailySaveLimit").value(20))
                .andReturn();

        // then
        String setCookie = sessionSetCookie(result);
        assertThat(setCookie).contains("HttpOnly", "Secure", "SameSite=Lax", "Max-Age=604800");

        // then: 로그인 뒤 요청에서도 쿠키 수명을 다시 내려보낸다
        MvcResult me = mockMvc.perform(get("/api/auth/me").cookie(sessionCookie(result)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(sessionSetCookie(me)).contains("Max-Age=604800");
    }

    @ParameterizedTest
    @CsvSource({
            "false, APPROVED,  member-pass-1234, member-pass-1234",  // 없는 아이디
            "true,  APPROVED,  member-pass-1234, wrong-pass-1234",   // 틀린 비밀번호
            "true,  PENDING,   member-pass-1234, wrong-pass-1234",   // 승인 대기 + 틀린 비밀번호
            "true,  SUSPENDED, member-pass-1234, wrong-pass-1234"    // 이용 중지 + 틀린 비밀번호
    })
    void 로그인_실패는_아이디_존재와_계정_상태를_드러내지_않고_세션을_만들지_않는다(
            boolean exists, UserStatus status, String storedPassword, String attemptPassword) throws Exception {
        // given
        String username = "nobody" + UUID.randomUUID().toString().substring(0, 8);
        if (exists) {
            username = createUser(status, storedPassword);
        }

        // when
        MvcResult result = login(username, attemptPassword, null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("아이디 또는 비밀번호가 맞지 않습니다."))
                .andReturn();

        // then
        assertThat(result.getResponse().getCookie("SESSION")).isNull();
    }

    @Test
    void 앞_72바이트만_같은_더_긴_비밀번호로는_로그인되지_않는다() throws Exception {
        // given: BCrypt는 72바이트 뒤를 버리므로, 막지 않으면 뒤에 무엇을 붙여도 통과한다
        String stored = "a".repeat(72);
        String username = createUser(UserStatus.APPROVED, stored);

        // when, then
        login(username, stored + "b", null)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
        login(username, stored, null).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
            "PENDING,   ACCOUNT_PENDING",
            "SUSPENDED, ACCOUNT_SUSPENDED"
    })
    void 승인_대기와_이용_중지는_비밀번호가_맞아야_상태를_알려주고_로그인되지_않는다(
            UserStatus status, String errorCode) throws Exception {
        // given
        String username = createUser(status, PASSWORD);

        // when
        MvcResult result = login(username, PASSWORD, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value(errorCode))
                .andReturn();

        // then
        assertThat(result.getResponse().getCookie("SESSION")).isNull();
    }

    @Test
    void 로그인하면_세션_ID가_바뀌고_로그아웃한_세션은_거부된다() throws Exception {
        // given: 데모로 로그인해 세션이 하나 있다
        MvcResult demo = mockMvc.perform(post("/api/auth/demo").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("DEMO"))
                .andReturn();
        Cookie before = sessionCookie(demo);
        String username = createUser(UserStatus.APPROVED, PASSWORD);

        // when: 같은 브라우저에서 회원으로 다시 로그인한다
        Cookie after = sessionCookie(login(username, PASSWORD, before).andExpect(status().isOk()).andReturn());

        // then: 세션 ID가 바뀌고 이전 ID로는 쓸 수 없다
        assertThat(after.getValue()).isNotEqualTo(before.getValue());
        mockMvc.perform(get("/api/auth/me").cookie(before)).andExpect(status().isUnauthorized());

        // when: 로그아웃한다
        mockMvc.perform(post("/api/auth/logout").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).cookie(after)).andExpect(status().isOk());

        // then: 로그아웃한 세션은 더 쓸 수 없다
        mockMvc.perform(get("/api/auth/me").cookie(after)).andExpect(status().isUnauthorized());
    }

    @Test
    void 마지막_사용_뒤_7일이_지나면_로그인이_풀리고_그_전에_쓰면_다시_센다() throws Exception {
        // given
        String username = createUser(UserStatus.APPROVED, PASSWORD);
        Cookie cookie = sessionCookie(login(username, PASSWORD, null).andExpect(status().isOk()).andReturn());

        // when, then: 6일 뒤에 쓰면 유지되고, 거기서 다시 6일 뒤(로그인부터 12일)에도 유지된다
        moveLastAccessBack(cookie, 6 * DAY_MILLIS);
        mockMvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isOk());
        moveLastAccessBack(cookie, 6 * DAY_MILLIS);
        mockMvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isOk());

        // when, then: 마지막 사용 뒤 7일 1분이 지나면 풀린다
        moveLastAccessBack(cookie, 7 * DAY_MILLIS + 60_000);
        mockMvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void 실제_서버에서_필터가_거절한_요청과_로그인하지_않은_요청이_정한_형식으로_나온다() throws Exception {
        // given: MockMvc는 /error로 넘기지 않으므로 실제 포트로 확인한다(Task 019에서 401로 바뀌던 문제)
        String base = "http://localhost:" + environment.getProperty("local.server.port");
        HttpClient client = HttpClient.newHttpClient();

        // when
        HttpResponse<String> doubleSlash = client.send(HttpRequest.newBuilder(URI.create(base + "/api//none")).build(),
                HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> anonymous = client.send(HttpRequest.newBuilder(URI.create(base + "/api/auth/me")).build(),
                HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> directError = client.send(HttpRequest.newBuilder(URI.create(base + "/error")).build(),
                HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(doubleSlash.statusCode()).isEqualTo(400);
        assertThat(doubleSlash.body()).contains("\"errorCode\":\"INVALID_REQUEST\"");
        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(anonymous.body()).contains("\"errorCode\":\"UNAUTHORIZED\"");
        assertThat(directError.statusCode()).isEqualTo(401);
    }

    // 테스트끼리 겹치지 않는 아이디로 회원을 만든다
    private String createUser(UserStatus status, String rawPassword) {
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        userRepository.save(User.create(username, passwordEncoder.encode(rawPassword), "회원",
                UserRole.MEMBER, status, Instant.now()));
        return username;
    }

    private org.springframework.test.web.servlet.ResultActions login(String username, String password, Cookie cookie)
            throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        var request = post("/api/auth/login").with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return mockMvc.perform(request);
    }

    // 한 응답에 SESSION 쿠키가 둘 올 수 있다(수명 연장 필터가 먼저, 로그인으로 바뀐 ID를 Spring Session이 나중에).
    // 브라우저는 마지막 것을 적용하므로 마지막 것을 쓴다
    private Cookie sessionCookie(MvcResult result) {
        String header = sessionSetCookie(result);
        String value = header.substring("SESSION=".length(), header.indexOf(';'));
        return new Cookie("SESSION", value);
    }

    private String sessionSetCookie(MvcResult result) {
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        assertThat(last).as("SESSION 쿠키").isNotNull();
        return last;
    }

    // 세션의 마지막 사용 시각을 과거로 옮겨 시간이 흐른 것처럼 만든다. 기다리지 않기 위해서다
    private void moveLastAccessBack(Cookie cookie, long millis) {
        String sessionId = new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
        int updated = jdbcClient.sql("""
                        UPDATE spring_session
                        SET last_access_time = last_access_time - :millis, expiry_time = expiry_time - :millis
                        WHERE session_id = :sessionId
                        """)
                .param("millis", millis)
                .param("sessionId", sessionId)
                .update();
        assertThat(updated).isEqualTo(1);
    }
}
