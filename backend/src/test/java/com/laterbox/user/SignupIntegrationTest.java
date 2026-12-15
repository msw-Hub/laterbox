package com.laterbox.user;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.RequestLimitRepository;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.service.SignupLimitProperties;
import com.laterbox.user.service.SignupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원가입 신청(Task 101, FR-14, SEC-10). 막는 사고:
 * 역할 값을 넣어 관리자로 가입, 가입하자마자 로그인, 같은 아이디 두 계정, 가입 요청을 끝없이 보내 승인 대기를 채우는 것.
 */
class SignupIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "signup-pass-1"; // 10자 이상

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    RequestLimitRepository requestLimitRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @Test
    void 역할과_상태를_넣어도_회원_승인_대기로_저장되고_로그인되지_않는다() throws Exception {
        // given: 관리자·승인됨을 몰래 넣은 요청
        String username = newUsername();
        String body = "{\"name\":\"  홍길동  \",\"username\":\"" + username + "\",\"password\":\"" + PASSWORD
                + "\",\"role\":\"ADMIN\",\"status\":\"APPROVED\"}";

        // when
        signup(body, newIp())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(cookie().doesNotExist("SESSION"));

        // then: 회원·승인 대기, 이름은 앞뒤 공백을 지우고, 비밀번호는 해시로만 저장된다
        User saved = userRepository.findByUsername(username).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(UserRole.MEMBER);
        assertThat(saved.getStatus()).isEqualTo(UserStatus.PENDING);
        assertThat(saved.getName()).isEqualTo("홍길동");
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();

        // then: 그 계정으로 로그인하면 승인 대기 403이다
        mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", "http://localhost:8080").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_PENDING"));
    }

    @Test
    void 이미_쓰는_아이디는_관리자_것도_409이고_username_칸을_짚는다() throws Exception {
        String username = newUsername();
        signup(body("회원", username, PASSWORD), newIp()).andExpect(status().isCreated());

        signup(body("다른 사람", username, PASSWORD), newIp())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("USERNAME_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("username"));
        signup(body("관리자 흉내", ADMIN_USERNAME, PASSWORD), newIp())
                .andExpect(status().isConflict());
        signup(body("데모 흉내", "demo", PASSWORD), newIp())
                .andExpect(status().isConflict());
        assertThat(jdbcClient.sql("SELECT count(*) FROM users WHERE username = :u").param("u", username)
                .query(Integer.class).single()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            // 아이디 3·4·32·33자와 대문자
            "abc, 홍길동, signup-pass-1, 400, username",
            "abcd, 홍길동, signup-pass-1, 201, ",
            "a2345678901234567890123456789012, 홍길동, signup-pass-1, 201, ",
            "a23456789012345678901234567890123, 홍길동, signup-pass-1, 400, username",
            "Abcd, 홍길동, signup-pass-1, 400, username",
            // 이름 0·1·50·51자 (공백만 있는 이름은 0자)
            "name0, '   ', signup-pass-1, 400, name",
            "name1, 가, signup-pass-1, 201, ",
            "name50, 가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차, signup-pass-1, 201, ",
            "name51, 가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가, signup-pass-1, 400, name",
            // 비밀번호 9·10자(조합 없음), 72·73바이트(한글 24자 = 72바이트, 한글 24자 + 영문 1자 = 73바이트)
            "pw9, 홍길동, 123456789, 400, password",
            "pw10, 홍길동, aaaaaaaaaa, 201, ",
            "pw72, 홍길동, 가나다라마바사아자차가나다라마바사아자차가나다라, 201, ",
            "pw73, 홍길동, 가나다라마바사아자차가나다라마바사아자차가나다라a, 400, password"
    })
    void 입력_규칙의_경계(String usernameBase, String name, String password, int expected, String field)
            throws Exception {
        // given: 아이디 경계 사례는 그대로 쓰고, 나머지는 겹치지 않게 뒤에 무작위 글자를 붙인다
        String username = usernameBase;
        if (!usernameBase.startsWith("a") && !usernameBase.equals("Abcd")) {
            username = usernameBase + "_" + UUID.randomUUID().toString().substring(0, 8);
        } else if (expected == 201) {
            userRepository.findByUsername(username).ifPresent(userRepository::delete); // 다시 돌려도 중복이 아니게
        }

        // when
        ResultActions result = signup(body(name, username, password), newIp());

        // then
        result.andExpect(status().is(expected));
        if (field != null) {
            result.andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
        }
    }

    @Test
    void 같은_IP는_1시간에_5번까지이고_실패한_신청도_세며_1시간_뒤_풀린다() throws Exception {
        // given: 성공 2번, 입력 오류 2번, 아이디 중복 1번 = 5번
        String ip = newIp();
        String taken = newUsername();
        signup(body("회원", taken, PASSWORD), ip).andExpect(status().isCreated());
        signup(body("회원", newUsername(), PASSWORD), ip).andExpect(status().isCreated());
        signup(body("회원", "AB", PASSWORD), ip).andExpect(status().isBadRequest());
        signup(body("", newUsername(), PASSWORD), ip).andExpect(status().isBadRequest());
        signup(body("회원", taken, PASSWORD), ip).andExpect(status().isConflict());

        // when, then: 6번째는 올바른 신청도 429이고, 막힌 동안은 세지 않는다
        signup(body("회원", newUsername(), PASSWORD), ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("SIGNUP_TEMPORARILY_UNAVAILABLE"));
        signup(body("회원", "AB", PASSWORD), ip).andExpect(status().isTooManyRequests()); // 입력 오류보다 먼저다
        assertThat(countOf(ip)).isEqualTo(5);

        // when, then: 1시간이 지나면 다시 받는다
        testClock.advance(Duration.ofHours(1).plusSeconds(1));
        signup(body("회원", newUsername(), PASSWORD), ip).andExpect(status().isCreated());
    }

    @Test
    void 꾸민_CF_Connecting_IP를_바꿔_보내도_가입_횟수를_피할_수_없다() throws Exception {
        String ip = newIp();
        for (int i = 0; i < 5; i++) {
            signup(body("회원", "AB", PASSWORD), ip, newIp()).andExpect(status().isBadRequest());
        }
        signup(body("회원", newUsername(), PASSWORD), ip, newIp()).andExpect(status().isTooManyRequests());
    }

    @Test
    void CSRF_토큰이_없거나_Origin이_다르면_403이고_횟수에_넣지_않는다() throws Exception {
        String ip = newIp();
        mockMvc.perform(post("/api/auth/signup").with(remoteAddr(ip)).header("Origin", "http://localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON).content(body("회원", newUsername(), PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
        mockMvc.perform(post("/api/auth/signup").with(CsrfSupport.validToken(mockMvc)).with(remoteAddr(ip))
                        .header("Origin", "https://evil.example").contentType(MediaType.APPLICATION_JSON)
                        .content(body("회원", newUsername(), PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
        assertThat(countOf(ip)).isNull();
    }

    @Test
    void 승인_대기가_20명이면_받지_않고_한_명_처리하면_다시_받는다() {
        // given: 다른 테스트가 만든 승인 대기 회원을 지우고 20명을 채운다. 설정값을 바꾼 서비스로 본다
        jdbcClient.sql("DELETE FROM users WHERE status = 'PENDING'").update();
        for (int i = 0; i < 20; i++) {
            userRepository.save(User.create(newUsername(), "hash", "대기", UserRole.MEMBER, UserStatus.PENDING,
                    Instant.now()));
        }
        SignupService service = newService(5);

        // when, then: 20명이면 막힌다
        assertThatThrownBy(() -> service.checkAvailable(newIp()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SIGNUP_TEMPORARILY_UNAVAILABLE);

        // when, then: 한 명을 처리(거절은 행 삭제)하면 받는다
        jdbcClient.sql("DELETE FROM users WHERE id = (SELECT min(id) FROM users WHERE status = 'PENDING')").update();
        service.checkAvailable(newIp());
    }

    @Test
    void 서버를_다시_켜도_가입_차단이_유지된다() {
        String ip = newIp();
        SignupService before = newService(2);
        before.recordAttempt(ip);
        before.recordAttempt(ip);

        SignupService afterRestart = newService(2);
        assertThatThrownBy(() -> afterRestart.checkAvailable(ip))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SIGNUP_TEMPORARILY_UNAVAILABLE);
    }

    // 승인 대기 상한 20, IP 허용 횟수만 바꾼 서비스. 새로 만들면 다시 켠 서버와 같다
    private SignupService newService(int ipMaxRequests) {
        SignupLimitProperties properties = new SignupLimitProperties(ipMaxRequests, Duration.ofHours(1),
                Duration.ofHours(1), 20, Duration.ofDays(1));
        return new SignupService(userRepository, requestLimitRepository, passwordEncoder, properties, testClock);
    }

    private Integer countOf(String ip) {
        return jdbcClient.sql("SELECT count FROM request_limits WHERE limit_type = 'SIGNUP_IP' AND limit_key = :key")
                .param("key", ip)
                .query(Integer.class)
                .optional()
                .orElse(null);
    }

    private static String body(String name, String username, String password) {
        return "{\"name\":\"" + name + "\",\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    private static String newUsername() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    // 테스트끼리 IP 횟수가 섞이지 않게 매번 다른 문서용 주소를 쓴다
    private static String newIp() {
        int value = Math.abs(UUID.randomUUID().hashCode());
        return "203.0." + (value % 250) + "." + (value / 250 % 250);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor remoteAddr(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private ResultActions signup(String body, String ip) throws Exception {
        return signup(body, ip, null);
    }

    private ResultActions signup(String body, String ip, String cfConnectingIp) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/auth/signup");
        if (cfConnectingIp != null) {
            request.header("CF-Connecting-IP", cfConnectingIp);
        }
        return mockMvc.perform(request.with(CsrfSupport.validToken(mockMvc)).with(remoteAddr(ip))
                .header("Origin", "http://localhost:8080")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
