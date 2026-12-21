package com.laterbox.user;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.service.MemberAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인 도중에 이용 중지가 끼어드는 경우(PR #52 검수 지적). 막는 사고:
 * 로그인이 "승인됨"을 읽고 비밀번호를 비교하는 사이 관리자가 중지하면, 중지 쪽의 세션 삭제가 끝난 뒤에 새 세션이 생겨 살아남는 것.
 * 비밀번호 비교(PasswordEncoder.matches) 안에서 다른 스레드로 중지를 실행하고 끝나길 기다려 그 순서를 그대로 만든다.
 * 스파이 빈 때문에 별도 스프링 컨텍스트가 뜨므로 이 한 가지만 따로 둔다.
 */
class SuspendDuringLoginIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "member-pass-1234";

    @MockitoSpyBean
    PasswordEncoder passwordEncoder;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    MemberAdminService memberAdminService;

    @Autowired
    JdbcClient jdbcClient;

    @Test
    void 비밀번호를_비교하는_사이_이용이_중지되면_로그인은_실패하고_세션이_남지_않는다() throws Exception {
        // given: 승인된 회원. 그 회원의 비밀번호를 비교하는 순간 한 번만 관리자가 이용을 중지한다
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User member = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        AtomicBoolean suspended = new AtomicBoolean(false);
        doAnswer(invocation -> {
            Object matched = invocation.callRealMethod();
            if (PASSWORD.equals(invocation.getArgument(0)) && suspended.compareAndSet(false, true)) {
                // 관리자 요청은 다른 스레드(다른 트랜잭션)다. 끝날 때까지 기다려 "중지가 먼저 끝남"을 만든다
                Thread admin = new Thread(() -> memberAdminService.suspend(member.getId()));
                admin.start();
                admin.join();
            }
            return matched;
        }).when(passwordEncoder).matches(any(), any());

        // when: 로그인한다
        mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", "http://localhost:8080").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                // then: 이용 중지로 거절되고
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_SUSPENDED"));

        // then: 그 회원의 세션은 DB에 하나도 없다
        assertThat(suspended).isTrue();
        assertThat(jdbcClient.sql("SELECT count(*) FROM spring_session WHERE principal_name = :name")
                .param("name", username).query(Integer.class).single()).isZero();
    }
}
