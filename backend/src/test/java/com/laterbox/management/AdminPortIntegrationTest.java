package com.laterbox.management;

import com.laterbox.global.security.AdminPort;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리 포트 분리 (PRD SEC-06, SEC-02~05, docs/API.md 4장, ROADMAP Task 027).
 * 관리 포트로는 그 포트에서 로그인한 관리자만 들어오고, 공개 포트로는 관리 경로가 보이지 않는다.
 * 401의 본문 형식은 실제 포트로 보낸 첫 테스트에서 본다. MockMvc는 sendError(401)를 /error로 넘기지 않아 본문이 비기 때문이다.
 */
class AdminPortIntegrationTest extends IntegrationTestSupport {

    private static final String ADMIN_ORIGIN = "http://localhost:8081";  // application.yaml 관리 포트 기본 허용 출처
    private static final String PUBLIC_ORIGIN = "http://localhost:8080"; // 공개 포트 허용 출처(관리 포트에서는 허용 안 됨)
    private static final String MEMBER_PASSWORD = "member-pass-1234";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AdminPort adminPort;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcClient jdbcClient;

    @LocalServerPort
    int publicPort;

    @Test
    void 실제_연결에서_공개_포트의_관리_경로와_관리_포트의_공개_경로는_404다() throws Exception {
        // given: 실제 Tomcat의 두 연결 문으로 요청한다(MockMvc가 아니라 진짜 포트)
        HttpClient client = HttpClient.newHttpClient();

        // when, then: 공개 포트로 관리 경로 → 로그인 여부와 상관없이 404
        HttpResponse<String> publicAdminPath = send(client, publicPort, "/internal/jobs/status");
        assertThat(publicAdminPath.statusCode()).isEqualTo(404);
        assertThat(publicAdminPath.body()).contains("\"errorCode\":\"NOT_FOUND\"");

        // when, then: 관리 포트로 공개 경로 → 404
        HttpResponse<String> adminPublicPath = send(client, adminPort.actualPort(), "/api/auth/me");
        assertThat(adminPublicPath.statusCode()).isEqualTo(404);

        // when, then: 관리 포트의 관리 경로는 열려 있고, 로그인하지 않았으면 401
        HttpResponse<String> adminPath = send(client, adminPort.actualPort(), "/internal/jobs/status");
        assertThat(adminPath.statusCode()).isEqualTo(401);
        assertThat(adminPath.body()).contains("\"errorCode\":\"UNAUTHORIZED\"");
    }

    @ParameterizedTest
    @CsvSource({
            "/%69nternal/jobs/status",      // %69는 i. 글자를 인코딩해 경로 비교를 피하려는 요청
            "/%69nternal/auth/csrf",
            "/internal",             // 끝 슬래시 없음
            "/internal/"             // 관리 경로의 맨 앞
    })
    void 공개_포트에서_인코딩하거나_모양을_바꾼_관리_경로도_404다(String path) throws Exception {
        // given: 공개 포트에서 로그인한 회원 세션도 들고 간다(PR #49 검수 지적 1)
        String username = saveUser(UserRole.MEMBER, UserStatus.APPROVED);
        Cookie memberSession = lastSessionCookie(mockMvc.perform(post("/api/auth/login")
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", PUBLIC_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(loginBody(username, MEMBER_PASSWORD)))
                .andExpect(status().isOk()).andReturn());
        HttpClient client = HttpClient.newHttpClient();

        // when: 실제 공개 포트로 로그인 없이, 그리고 회원 세션으로 보낸다
        HttpResponse<String> anonymous = send(client, publicPort, path);
        HttpRequest withSession = HttpRequest.newBuilder(URI.create("http://localhost:" + publicPort + path))
                .header("Cookie", "SESSION=" + memberSession.getValue()).GET().build();
        HttpResponse<String> member = client.send(withSession, HttpResponse.BodyHandlers.ofString());

        // then: 둘 다 관리 API에 닿지 않고 404다
        assertThat(anonymous.statusCode()).isEqualTo(404);
        assertThat(member.statusCode()).isEqualTo(404);
    }

    @Test
    void 관리_포트에서_로그인한_관리자만_응답을_받는다() throws Exception {
        // given: 로그인하지 않은 요청은 401
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()))
                .andExpect(status().isUnauthorized());

        // when: 관리 포트에서 관리자로 로그인한다
        MvcResult login = adminLogin(ADMIN_USERNAME, ADMIN_PASSWORD, newIp())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.dailySaveLimit").doesNotExist())
                .andReturn();

        // then: 그 세션으로 관리 경로가 응답한다
        Cookie adminSession = lastSessionCookie(login);
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.countsByTypeAndStatus").exists());

        // when: 관리 포트에서 로그아웃한다(PR #49 검수 지적 2)
        mockMvc.perform(post("/internal/auth/logout").with(onAdminPort()).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ADMIN_ORIGIN).cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());

        // then: 로그아웃한 세션은 더 이상 통하지 않는다
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(adminSession))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 관리_포트의_CSRF_토큰_발급이_동작한다() throws Exception {
        MvcResult result = mockMvc.perform(get("/internal/auth/csrf").with(onAdminPort()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(result.getResponse().getCookie("XSRF-TOKEN")).isNotNull();
    }

    @ParameterizedTest
    @CsvSource({
            "MEMBER, APPROVED",
            "MEMBER, PENDING", // 승인 대기라는 것도 알려 주지 않는다
            "MEMBER, SUSPENDED"
    })
    void 관리자가_아닌_계정은_비밀번호가_맞아도_로그인_실패와_같은_401이다(UserRole role, UserStatus userStatus) throws Exception {
        // given
        String username = saveUser(role, userStatus);

        // when, then
        adminLogin(username, MEMBER_PASSWORD, newIp())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void 데모_계정은_관리_포트에_로그인할_수_없다() throws Exception {
        // 데모 비밀번호는 아무도 모르는 임의 값이므로 어떤 값이든 로그인 실패와 같다
        adminLogin("demo", "any-password-1234", newIp())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void 관리_포트_로그인도_CSRF_토큰이_없거나_Origin이_허용되지_않으면_403이다() throws Exception {
        String body = loginBody(ADMIN_USERNAME, ADMIN_PASSWORD);

        // 1. CSRF 토큰 없음
        mockMvc.perform(post("/internal/auth/login").with(onAdminPort()).header("Origin", ADMIN_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));

        // 2. 공개 주소의 Origin은 관리 포트에서 허용되지 않는다
        mockMvc.perform(post("/internal/auth/login").with(onAdminPort()).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", PUBLIC_ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
    }

    @Test
    void 관리_포트_로그인도_실패가_쌓이면_막힌다() throws Exception {
        // given: 같은 계정으로 5번 틀린다(계정 기준 5회, SEC-02)
        String username = "nobody" + UUID.randomUUID().toString().substring(0, 8);
        String ip = newIp();
        for (int i = 0; i < 5; i++) {
            adminLogin(username, "wrong-password-1", ip).andExpect(status().isUnauthorized());
        }

        // when, then
        adminLogin(username, "wrong-password-1", ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("LOGIN_RATE_LIMITED"));
    }

    @Test
    void 관리자가_공개_포트에서_만든_세션은_관리_포트에서_401이다() throws Exception {
        // given: 공개 포트에서 관리자로 로그인한다
        MvcResult publicLogin = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", PUBLIC_ORIGIN).contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(ADMIN_USERNAME, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();

        // when, then: 같은 세션 번호를 관리 포트에 보낸다
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(lastSessionCookie(publicLogin)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 회원과_데모의_공개_포트_세션으로_관리_경로를_부르면_401이다() throws Exception {
        // given
        String username = saveUser(UserRole.MEMBER, UserStatus.APPROVED);
        Cookie memberSession = lastSessionCookie(mockMvc.perform(post("/api/auth/login")
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", PUBLIC_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(loginBody(username, MEMBER_PASSWORD)))
                .andExpect(status().isOk()).andReturn());
        Cookie demoSession = lastSessionCookie(mockMvc.perform(post("/api/auth/demo")
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", PUBLIC_ORIGIN))
                .andExpect(status().isOk()).andReturn());

        // when, then
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(memberSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(demoSession))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 관리_포트_세션은_30분_동안_쓰지_않으면_끝나고_공개_포트_세션은_그대로다() throws Exception {
        // given: 관리 포트 세션과 공개 포트 세션을 하나씩 만든다
        Cookie adminSession = lastSessionCookie(adminLogin(ADMIN_USERNAME, ADMIN_PASSWORD, newIp())
                .andExpect(status().isOk()).andReturn());
        Cookie publicSession = lastSessionCookie(mockMvc.perform(post("/api/auth/login")
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", PUBLIC_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(loginBody(ADMIN_USERNAME, ADMIN_PASSWORD)))
                .andExpect(status().isOk()).andReturn());

        // then: 저장된 유지 시간이 포트마다 다르다(관리 30분, 공개 7일)
        assertThat(maxInactiveSeconds(adminSession)).isEqualTo(30 * 60);
        assertThat(maxInactiveSeconds(publicSession)).isEqualTo(7 * 24 * 60 * 60);

        // when: 두 세션 모두 31분 동안 쓰지 않은 것으로 만든다
        long thirtyOneMinutes = 31L * 60 * 1000;
        moveLastAccessBack(adminSession, thirtyOneMinutes);
        moveLastAccessBack(publicSession, thirtyOneMinutes);

        // then: 관리 포트 세션은 끝났고, 공개 포트 세션은 살아 있다
        mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(adminSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").cookie(publicSession))
                .andExpect(status().isOk());
    }

    // MockMvc 요청을 관리 포트로 들어온 것처럼 만든다. 포트 판단은 받은 쪽 포트(localPort)로 한다
    private RequestPostProcessor onAdminPort() {
        int port = adminPort.actualPort();
        return request -> {
            request.setLocalPort(port);
            request.setServerPort(port);
            return request;
        };
    }

    private ResultActions adminLogin(String username, String password, String ip) throws Exception {
        return mockMvc.perform(post("/internal/auth/login").with(onAdminPort()).with(CsrfSupport.validToken(mockMvc))
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .header("Origin", ADMIN_ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(username, password)));
    }

    private String loginBody(String username, String password) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    // 정한 역할·상태의 계정을 만들고 아이디를 돌려준다
    private String saveUser(UserRole role, UserStatus userStatus) {
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        userRepository.save(User.create(username, passwordEncoder.encode(MEMBER_PASSWORD), "회원",
                role, userStatus, Instant.now()));
        return username;
    }

    // 다른 테스트의 IP 실패 횟수와 섞이지 않게 문서용 대역(192.0.2.0/24)에서 아무 주소나 고른다
    private String newIp() {
        return "192.0.2." + ThreadLocalRandom.current().nextInt(1, 255);
    }

    private HttpResponse<String> send(HttpClient client, int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // 한 응답에 SESSION 쿠키가 둘 올 수 있어 브라우저처럼 마지막 것을 쓴다
    private Cookie lastSessionCookie(MvcResult result) {
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        assertThat(last).as("SESSION 쿠키").isNotNull();
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }

    private String sessionId(Cookie cookie) {
        return new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
    }

    private int maxInactiveSeconds(Cookie cookie) {
        return jdbcClient.sql("SELECT max_inactive_interval FROM spring_session WHERE session_id = :id")
                .param("id", sessionId(cookie))
                .query(Integer.class)
                .single();
    }

    // 세션의 마지막 사용 시각을 과거로 옮겨 시간이 흐른 것처럼 만든다
    private void moveLastAccessBack(Cookie cookie, long millis) {
        int updated = jdbcClient.sql("""
                        UPDATE spring_session
                        SET last_access_time = last_access_time - :millis, expiry_time = expiry_time - :millis
                        WHERE session_id = :id
                        """)
                .param("millis", millis)
                .param("id", sessionId(cookie))
                .update();
        assertThat(updated).isEqualTo(1);
    }
}
