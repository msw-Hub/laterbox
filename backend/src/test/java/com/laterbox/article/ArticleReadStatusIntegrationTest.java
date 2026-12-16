package com.laterbox.article;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 읽음 표시(FR-12, Task 100). 막는 사고: 글을 열기만 했는데 읽음이 되는 것, 바꾼 상태가 필터에 반영되지 않는 것,
 * 삭제한 글이 바뀌는 것, 값이 없는 요청이 안 읽음으로 덮어쓰는 것. 남의 글 404는 ArticleIdorIntegrationTest,
 * 데모 403은 DemoReadOnlyIntegrationTest, 검색과 함께 거는 필터는 ArticleSearchIntegrationTest가 본다.
 */
class ArticleReadStatusIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 새_글은_안_읽음이고_읽기만_해서는_바뀌지_않으며_직접_바꾼_값이_필터에_반영된다() throws Exception {
        // given: 막 저장한 글
        Member member = newMember();
        long id = insertArticle(member.id());

        // when, then: 읽어도 안 읽음 그대로
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(jsonPath("$.data.isRead").value(false));
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(jsonPath("$.data.isRead").value(false));

        // when, then: 읽음으로 바꾸면 안 읽음 필터에서 빠지고 읽음 필터에 나온다
        change(member, id, "{\"isRead\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.isRead").value(true));
        expectCount(member, "UNREAD", 0);
        expectCount(member, "READ", 1);

        // when, then: 다시 안 읽음으로
        change(member, id, "{\"isRead\":false}").andExpect(status().isOk());
        expectCount(member, "UNREAD", 1);
        expectCount(member, "READ", 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"isRead\":null}", "{\"isRead\":\"yes\"}"})
    void 읽음_값이_없거나_형식이_틀리면_400이다(String body) throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id());

        // when, then
        change(member, id, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("isRead"));
    }

    @Test
    void 잘못된_읽음_필터는_400이고_삭제한_글은_404다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id());
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", id).update();

        // when, then (S34b)
        mockMvc.perform(get("/api/articles").param("readStatus", "UNKNOWN").cookie(member.session()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("readStatus"));
        change(member, id, "{\"isRead\":true}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"));
    }

    private ResultActions change(Member member, long id, String body) throws Exception {
        return mockMvc.perform(patch("/api/articles/" + id + "/read").with(CsrfSupport.validToken(mockMvc))
                .header("Origin", ORIGIN).cookie(member.session())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expectCount(Member member, String readStatus, int expected) throws Exception {
        mockMvc.perform(get("/api/articles").param("readStatus", readStatus).cookie(member.session()))
                .andExpect(jsonPath("$.data.items", hasSize(expected)))
                .andExpect(jsonPath("$.data.totalElements").value(expected))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(1));
    }

    private record Member(Long id, Cookie session) {
    }

    private Member newMember() throws Exception {
        String username = "d" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        return new Member(user.getId(), login(username));
    }

    private long insertArticle(Long userId) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', 'PENDING', 'WAITING', 'NONE', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url)
                .query(Long.class).single();
    }

    private Cookie login(String username) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }
}
