package com.laterbox.user.service;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.RequestLimitRepository;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 비밀번호를 끝없이 대입하는 공격(SEC-02)과, 막힌 응답으로 아이디 존재가 드러나는 사고(SEC-10)를 막는다.
 * 차단이 서버 메모리가 아니라 DB에 있어 다시 켜도 유지되는지, 오래된 기록만 지워지는지도 본다.
 */
class LoginLimitIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "member-pass-1234";
    private static final String WRONG = "wrong-pass-1234";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    RequestLimitRepository requestLimitRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void 같은_계정으로_5회_실패하면_막히고_막힌_동안은_세지_않으며_15분_뒤_풀린다(boolean exists) throws Exception {
        // given: 있는 아이디와 없는 아이디가 같은 결과여야 한다
        String ip = newIp();
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        if (exists) {
            createUser(username);
        }
        for (int i = 0; i < 5; i++) {
            login(username, WRONG, ip).andExpect(status().isUnauthorized());
        }

        // when, then: 맞는 비밀번호도 같은 429다
        login(username, PASSWORD, ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("LOGIN_RATE_LIMITED"))
                .andExpect(jsonPath("$.detail").value("로그인 시도가 너무 많습니다. 잠시 후 다시 시도해 주세요."));
        login(username, WRONG, ip).andExpect(status().isTooManyRequests());
        assertThat(countOf("LOGIN_ACCOUNT", username)).isEqualTo(5);

        // when, then: 15분이 지나면 풀린다
        testClock.advance(Duration.ofMinutes(15).plusSeconds(1));
        if (exists) {
            login(username, PASSWORD, ip).andExpect(status().isOk());
        } else {
            login(username, PASSWORD, ip).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void 여러_계정에_걸쳐_같은_IP로_20회_실패하면_그_IP가_막히고_꾸민_CF_Connecting_IP로_피할_수_없다() throws Exception {
        // given: 매번 다른 CF-Connecting-IP를 붙여도, 믿는 출발지가 아니므로(기본 설정) 출발지 주소로 센다
        String ip = newIp();
        for (int i = 0; i < 20; i++) {
            login("nobody" + i + UUID.randomUUID().toString().substring(0, 6), WRONG, ip, newIp())
                    .andExpect(status().isUnauthorized());
        }

        // when, then: 처음 보는 아이디라도 막힌다. 입력 형식 오류보다도 먼저다(docs/API.md 3.1)
        login("fresh" + UUID.randomUUID().toString().substring(0, 6), WRONG, ip)
                .andExpect(status().isTooManyRequests());
        login("", "", ip).andExpect(status().isTooManyRequests());
    }

    @Test
    void 설정값을_바꾸면_그대로_적용되고_서버를_다시_켜도_차단이_유지된다() {
        // given: 허용 2회로 바꾼 설정
        LoginLimitProperties twice = new LoginLimitProperties(2, 20, Duration.ofMinutes(15),
                Duration.ofMinutes(15), Duration.ofDays(1));
        String ip = newIp();
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        LoginLimitService before = new LoginLimitService(requestLimitRepository, twice, testClock);

        // when: 2회 실패한 뒤 새로 만든 서비스(다시 켠 서버)로 확인한다
        before.recordFailure(ip, username);
        before.recordFailure(ip, username);
        LoginLimitService afterRestart = new LoginLimitService(requestLimitRepository, twice, testClock);

        // then
        assertThatThrownBy(() -> afterRestart.checkNotBlocked(newIp(), username))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_RATE_LIMITED);
    }

    @Test
    void 세는_시간과_차단이_끝나고_하루가_지난_기록만_지워진다() {
        // given: 지금을 기준으로 세 가지 기록을 만든다
        Instant now = testClock.instant();
        String oldCount = newIp();      // 이틀 전에 1회 실패, 막히지 않음 → 지움
        String oldBlock = newIp();      // 25시간 전에 막혔다가 풀림 → 지움
        String recentBlock = newIp();   // 1시간 전에 막혔다가 풀림 → 남김
        increase(oldCount, now.minus(Duration.ofDays(2)), 20);
        increase(oldBlock, now.minus(Duration.ofHours(25)).minus(Duration.ofMinutes(15)), 1);
        increase(recentBlock, now.minus(Duration.ofHours(1)).minus(Duration.ofMinutes(15)), 1);

        // when
        LoginLimitService service = new LoginLimitService(requestLimitRepository,
                new LoginLimitProperties(5, 20, Duration.ofMinutes(15), Duration.ofMinutes(15), Duration.ofDays(1)),
                testClock);
        service.deleteFinishedRecords();

        // then
        assertThat(countOf("LOGIN_IP", oldCount)).isNull();
        assertThat(countOf("LOGIN_IP", oldBlock)).isNull();
        assertThat(countOf("LOGIN_IP", recentBlock)).isEqualTo(1);
    }

    // 지정한 시각에 실패 1회를 기록한다. maxCount가 1이면 바로 15분 차단이 걸린다
    private void increase(String ip, Instant at, int maxCount) {
        requestLimitRepository.increase("LOGIN_IP", ip, at, at.minus(Duration.ofMinutes(15)), maxCount,
                at.plus(Duration.ofMinutes(15)));
    }

    private Integer countOf(String type, String key) {
        return jdbcClient.sql("SELECT count FROM request_limits WHERE limit_type = :type AND limit_key = :key")
                .param("type", type)
                .param("key", key)
                .query(Integer.class)
                .optional()
                .orElse(null);
    }

    private void createUser(String username) {
        userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
    }

    // 테스트끼리 IP 횟수가 섞이지 않게 매번 다른 문서용 주소를 쓴다
    private static String newIp() {
        int value = Math.abs(UUID.randomUUID().hashCode());
        return "198.51." + (value % 250) + "." + (value / 250 % 250);
    }

    private ResultActions login(String username, String password, String ip) throws Exception {
        return login(username, password, ip, null);
    }

    private ResultActions login(String username, String password, String ip, String cfConnectingIp)
            throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        MockHttpServletRequestBuilder request = post("/api/auth/login");
        if (cfConnectingIp != null) {
            request.header("CF-Connecting-IP", cfConnectingIp);
        }
        return mockMvc.perform(request
                .with(csrf())
                .with(mockRequest -> {
                    mockRequest.setRemoteAddr(ip);
                    return mockRequest;
                })
                .header("Origin", "http://localhost:8080")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
