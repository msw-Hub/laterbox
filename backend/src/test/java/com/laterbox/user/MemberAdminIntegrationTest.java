package com.laterbox.user;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.repository.ArticleRepository;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원 관리 API(Task 102, FR-15, SEC-09). 막는 사고:
 * 회원·데모가 남을 승인하거나 중지하는 것, 이용을 중지해도 이미 열린 세션으로 계속 쓰는 것,
 * 관리자·데모 계정을 중지하거나 목록에 드러내는 것, 맞지 않는 상태 변경.
 */
class MemberAdminIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "member-pass-1234";
    private static final String ORIGIN = "http://localhost:8080";
    private static final String[] ACTIONS = {"approve", "reject", "suspend", "restore"};

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    ArticleRepository articleRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @ParameterizedTest
    @ValueSource(strings = {"MEMBER", "DEMO"})
    void 회원과_데모는_모든_회원_관리_API에서_ADMIN_REQUIRED이고_상태는_그대로다(String role) throws Exception {
        // given: 승인 대기 회원 하나와, 호출할 회원·데모 세션
        User target = saveMember(UserStatus.PENDING);
        Cookie session = memberOrDemoSession(role);

        // when, then: 목록과 네 가지 변경 모두 403 ADMIN_REQUIRED
        mockMvc.perform(get("/api/admin/members").cookie(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ADMIN_REQUIRED"));
        for (String action : ACTIONS) {
            change(session, target.getId(), action)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.errorCode").value("ADMIN_REQUIRED"));
        }
        assertThat(statusOf(target.getId())).isEqualTo(UserStatus.PENDING);
    }

    @Test
    void 로그인하지_않으면_401이고_CSRF나_Origin이_틀리면_403이며_상태는_그대로다() throws Exception {
        User target = saveMember(UserStatus.PENDING);
        Cookie admin = adminSession();

        mockMvc.perform(get("/api/admin/members")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/members/" + target.getId() + "/approve")
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/members/" + target.getId() + "/approve")
                        .cookie(admin).header("Origin", ORIGIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
        mockMvc.perform(post("/api/admin/members/" + target.getId() + "/approve")
                        .with(CsrfSupport.validToken(mockMvc)).cookie(admin).header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));
        assertThat(statusOf(target.getId())).isEqualTo(UserStatus.PENDING);
    }

    @Test
    void 승인_중지_다시_허용의_흐름과_중지하면_열린_세션이_모두_끝난다() throws Exception {
        // given: 승인 대기 회원과 다른 회원 하나
        User member = saveMember(UserStatus.PENDING);
        User other = saveMember(UserStatus.APPROVED);
        Cookie admin = adminSession();
        long articleId = articleRepository.save(Article.create(member.getId(), "https://example.com/a",
                "https://example.com/a", "example.com", Instant.now())).getId();

        // when, then: 승인 전에는 로그인 403
        login(member.getUsername()).andExpect(status().isForbidden());

        // when, then: 승인하면 로그인된다
        change(admin, member.getId(), "approve")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        Cookie first = sessionOf(login(member.getUsername()).andExpect(status().isOk()));
        Cookie second = sessionOf(login(member.getUsername()).andExpect(status().isOk()));
        Cookie otherSession = sessionOf(login(other.getUsername()).andExpect(status().isOk()));

        // when: 이용을 중지한다
        change(admin, member.getId(), "suspend")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        // then: 열린 세션 두 개 모두 다음 요청이 401, 새 로그인은 403, 다른 회원 세션은 그대로
        mockMvc.perform(get("/api/auth/me").cookie(first)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me").cookie(second)).andExpect(status().isUnauthorized());
        login(member.getUsername())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_SUSPENDED"));
        mockMvc.perform(get("/api/auth/me").cookie(otherSession)).andExpect(status().isOk());

        // when, then: 다시 허용하면 로그인되고 글은 그대로다
        change(admin, member.getId(), "restore")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        login(member.getUsername()).andExpect(status().isOk());
        assertThat(articleRepository.findById(articleId)).isPresent();
    }

    @Test
    void 목록에는_회원만_최신_신청순으로_나오고_관리자와_데모는_없다() throws Exception {
        User older = saveMember(UserStatus.PENDING);
        User newer = saveMember(UserStatus.PENDING);
        User approved = saveMember(UserStatus.APPROVED);

        ResultActions result = mockMvc.perform(get("/api/admin/members").cookie(adminSession()))
                .andExpect(status().isOk());

        String body = result.andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("\"" + ADMIN_USERNAME + "\"", "\"demo\"", "passwordHash", "password");
        assertThat(body.indexOf(newer.getUsername())).isLessThan(body.indexOf(older.getUsername()));
        result.andExpect(jsonPath("$.data.members[?(@.username == '" + approved.getUsername() + "')].appliedAt")
                .exists());
    }

    @Test
    void 거절하면_신청_정보가_지워지고_다시_거절하면_404다() throws Exception {
        User pending = saveMember(UserStatus.PENDING);
        Cookie admin = adminSession();

        change(admin, pending.getId(), "reject")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(userRepository.findById(pending.getId())).isEmpty();
        change(admin, pending.getId(), "reject")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("MEMBER_NOT_FOUND"));
    }

    @ParameterizedTest
    @CsvSource({
            "APPROVED, reject",   // 승인된 회원 거절
            "APPROVED, approve",  // 이미 승인됨
            "PENDING, suspend",   // 승인 대기 회원 이용 중지
            "PENDING, restore",
            "SUSPENDED, approve"
    })
    void 맞지_않는_상태_변경은_409이고_상태는_그대로다(UserStatus from, String action) throws Exception {
        User member = saveMember(from);

        change(adminSession(), member.getId(), action)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_MEMBER_STATUS"));
        assertThat(statusOf(member.getId())).isEqualTo(from);
    }

    @Test
    void 관리자와_데모_계정은_변경할_수_없고_숫자가_아닌_번호는_400이다() throws Exception {
        Cookie admin = adminSession();
        Long adminId = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId();
        Long demoId = userRepository.findByUsername("demo").orElseThrow().getId();

        change(admin, adminId, "suspend")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MEMBER_NOT_MANAGEABLE"));
        change(admin, demoId, "suspend")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MEMBER_NOT_MANAGEABLE"));
        mockMvc.perform(post("/api/admin/members/abc/approve").with(CsrfSupport.validToken(mockMvc))
                        .cookie(admin).header("Origin", ORIGIN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        assertThat(statusOf(adminId)).isEqualTo(UserStatus.APPROVED);
        assertThat(statusOf(demoId)).isEqualTo(UserStatus.APPROVED);
    }

    private ResultActions change(Cookie session, Long memberId, String action) throws Exception {
        return mockMvc.perform(post("/api/admin/members/" + memberId + "/" + action)
                .with(CsrfSupport.validToken(mockMvc)).cookie(session).header("Origin", ORIGIN));
    }

    private Cookie adminSession() throws Exception {
        return sessionOf(loginWith(ADMIN_USERNAME, ADMIN_PASSWORD).andExpect(status().isOk()));
    }

    private Cookie memberOrDemoSession(String role) throws Exception {
        if (role.equals("DEMO")) {
            return sessionOf(mockMvc.perform(post("/api/auth/demo").with(CsrfSupport.validToken(mockMvc))
                    .header("Origin", ORIGIN)).andExpect(status().isOk()));
        }
        return sessionOf(login(saveMember(UserStatus.APPROVED).getUsername()).andExpect(status().isOk()));
    }

    private ResultActions login(String username) throws Exception {
        return loginWith(username, PASSWORD);
    }

    private ResultActions loginWith(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                .with(request -> {
                    request.setRemoteAddr("192.0.2." + (int) (Math.random() * 250)); // 실패 제한이 섞이지 않게
                    return request;
                })
                .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private static Cookie sessionOf(ResultActions result) {
        return result.andReturn().getResponse().getCookie("SESSION");
    }

    private User saveMember(UserStatus status) {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, status, Instant.now()));
    }

    private UserStatus statusOf(Long userId) {
        return userRepository.findById(userId).orElseThrow().getStatus();
    }
}
