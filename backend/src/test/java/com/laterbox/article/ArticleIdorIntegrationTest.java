package com.laterbox.article;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.service.AccountInitializer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 글 ID만 바꿔 다른 사용자의 글을 읽거나 지우는 사고(IDOR)를 막는다(PRD SEC-07, 2장, 삭제는 Task 059).
 * 관리자도 회원의 글을 볼 수 없고, 남의 글·없는 글은 같은 404여서 글이 있는지도 드러나지 않는다.
 */
class ArticleIdorIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    UserRepository userRepository;

    @Autowired
    ArticleRepository articleRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JdbcClient jdbcClient;

    @ParameterizedTest
    @CsvSource({
            "MEMBER_A, MEMBER_A, 200", // 내 글은 읽힌다
            "MEMBER_A, MEMBER_B, 404",
            "MEMBER_A, ADMIN,    404", // 관리자도 회원의 글을 볼 수 없다
            "MEMBER_A, DEMO,     404",
            "ADMIN,    MEMBER_A, 404",
            "ADMIN,    DEMO,     404",
            "DEMO,     MEMBER_A, 404",
            "DEMO,     ADMIN,    404",
            "NONE,     MEMBER_A, 404"  // 없는 글 ID
    })
    void 다른_사용자의_글은_없는_글과_같은_404다(String owner, String viewer, int expectedStatus) throws Exception {
        // given: 관리자, 회원 2명, 데모가 각자 로그인하고, 주인 쪽에 글이 하나 있다
        Map<String, Long> userIds = new HashMap<>();
        Map<String, Cookie> sessions = new HashMap<>();
        prepareUsers(userIds, sessions);
        long articleId = Long.MAX_VALUE; // 없는 글
        if (!owner.equals("NONE")) {
            articleId = saveArticle(userIds.get(owner));
        }

        // when, then
        if (expectedStatus == 200) {
            mockMvc.perform(get("/api/articles/" + articleId).cookie(sessions.get(viewer)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.id").value(articleId))
                    .andExpect(jsonPath("$.data.extractStatus").value("PENDING"))
                    .andExpect(jsonPath("$.data.summaryType").value("NONE"))
                    .andExpect(jsonPath("$.data.contentHtml").value("<p>비밀 본문</p>"));
        } else {
            mockMvc.perform(get("/api/articles/" + articleId).cookie(sessions.get(viewer)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"))
                    .andExpect(jsonPath("$.detail").value("글을 찾을 수 없습니다."))
                    .andExpect(jsonPath("$.data").doesNotExist());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "MEMBER_A, MEMBER_B",
            "MEMBER_A, ADMIN",   // 관리자도 회원의 글을 지울 수 없다
            "ADMIN,    MEMBER_A",
            "NONE,     MEMBER_A" // 없는 글 ID
    })
    void 다른_사용자의_글_삭제는_없는_글과_같은_404이고_글은_그대로다(String owner, String actor) throws Exception {
        // given: 주인 쪽에 글이 하나 있다(데모의 삭제는 DemoReadOnlyIntegrationTest에서 403)
        Map<String, Long> userIds = new HashMap<>();
        Map<String, Cookie> sessions = new HashMap<>();
        prepareUsers(userIds, sessions);
        long articleId = Long.MAX_VALUE; // 없는 글
        if (!owner.equals("NONE")) {
            articleId = saveArticle(userIds.get(owner));
        }

        // when, then
        mockMvc.perform(delete("/api/articles/" + articleId).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(sessions.get(actor)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("글을 찾을 수 없습니다."));
        if (!owner.equals("NONE")) {
            assertThat(articleRepository.findById(articleId).orElseThrow().getDeletedAt()).isNull();
        }
    }

    @ParameterizedTest
    @CsvSource({
            "MEMBER_A, MEMBER_B",
            "MEMBER_A, ADMIN",   // 관리자도 회원 글의 읽음 여부를 바꿀 수 없다
            "ADMIN,    MEMBER_A",
            "NONE,     MEMBER_A" // 없는 글 ID
    })
    void 다른_사용자의_글_읽음_변경은_404이고_상태는_그대로다(String owner, String actor) throws Exception {
        // given: 주인 쪽에 안 읽은 글이 하나 있다(데모의 변경은 DemoReadOnlyIntegrationTest에서 403)
        Map<String, Long> userIds = new HashMap<>();
        Map<String, Cookie> sessions = new HashMap<>();
        prepareUsers(userIds, sessions);
        long articleId = Long.MAX_VALUE; // 없는 글
        if (!owner.equals("NONE")) {
            articleId = saveArticle(userIds.get(owner));
        }

        // when, then
        mockMvc.perform(patch("/api/articles/" + articleId + "/read").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(sessions.get(actor))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isRead\":true}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"));
        if (!owner.equals("NONE")) {
            assertThat(articleRepository.findById(articleId).orElseThrow().isRead()).isFalse();
        }
    }

    // 관리자(테스트 설정값으로 만든 계정), 회원 A·B(새로 만든 승인 회원), 데모로 로그인한다
    private void prepareUsers(Map<String, Long> userIds, Map<String, Cookie> sessions) throws Exception {
        userIds.put("ADMIN", userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId());
        sessions.put("ADMIN", login(ADMIN_USERNAME, ADMIN_PASSWORD));
        userIds.put("DEMO", userRepository.findByUsername(AccountInitializer.DEMO_USERNAME).orElseThrow().getId());
        sessions.put("DEMO", lastSessionCookie(mockMvc.perform(post("/api/auth/demo")
                .with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN)).andReturn()));
        String[] members = {"MEMBER_A", "MEMBER_B"};
        for (String key : members) {
            String username = "m" + UUID.randomUUID().toString().substring(0, 12);
            User member = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                    UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
            userIds.put(key, member.getId());
            sessions.put(key, login(username, PASSWORD));
        }
    }

    private long saveArticle(Long userId) {
        String url = "https://example.com/" + UUID.randomUUID();
        Article article = articleRepository.save(Article.create(userId, url, url, "example.com", Instant.now()));
        // 본문이 있는 글이어야 남의 본문이 새지 않는지까지 확인된다
        jdbcClient.sql("INSERT INTO article_contents (article_id, content_html, content_truncated) VALUES (:id, :html, false)")
                .param("id", article.getId()).param("html", "<p>비밀 본문</p>").update();
        return article.getId();
    }

    private Cookie login(String username, String password) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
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
