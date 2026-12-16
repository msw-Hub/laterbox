package com.laterbox.article;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 글 읽기(FR-07, PRD 5.3, Task 061). 막는 사고: 저장한 본문·대체 요약·작성자가 응답에서 빠지거나 뒤섞이는 것,
 * 수집 전 글이 본문 때문에 오류가 나는 것. 남의 글 404는 ArticleIdorIntegrationTest, 삭제한 글 404는 ArticleDeleteIntegrationTest가 본다.
 */
class ArticleReadIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";
    private static final Instant SAVED_AT = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 수집이_끝난_글은_본문과_대체_요약과_작성자를_준다() throws Exception {
        // given: 수집이 끝난 글(본문 잘림, 대체 요약은 메타 설명)
        Member member = newMember();
        long id = insertArticle(member.id(), "제목", "글쓴이", "COMPLETED", "PENDING", "META_DESCRIPTION");
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary)
                        VALUES (:id, '<p>정제 본문</p>', true, '<b>는 글자 그대로 요약')
                        """).param("id", id).update();

        // when, then: 요약은 HTML이 아니라 글자 그대로 내려간다
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("제목"))
                .andExpect(jsonPath("$.data.author").value("글쓴이"))
                .andExpect(jsonPath("$.data.savedAt").value("2026-12-01T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.summaryType").value("META_DESCRIPTION"))
                .andExpect(jsonPath("$.data.fallbackSummary").value("<b>는 글자 그대로 요약"))
                .andExpect(jsonPath("$.data.contentHtml").value("<p>정제 본문</p>"))
                .andExpect(jsonPath("$.data.contentTruncated").value(true))
                .andExpect(jsonPath("$.data.summaryLines", hasSize(0)))
                .andExpect(jsonPath("$.data.tags", hasSize(0)));
    }

    @Test
    void 수집_전_글은_본문과_요약이_null이다() throws Exception {
        // given: 막 저장한 글
        Member member = newMember();
        long id = insertArticle(member.id(), null, null, "PENDING", "WAITING", "NONE");

        // when, then
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title", nullValue()))
                .andExpect(jsonPath("$.data.summaryType").value("NONE"))
                .andExpect(jsonPath("$.data.fallbackSummary", nullValue()))
                .andExpect(jsonPath("$.data.contentHtml", nullValue()))
                .andExpect(jsonPath("$.data.contentTruncated").value(false));
    }

    private record Member(Long id, Cookie session) {
    }

    private Member newMember() throws Exception {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        return new Member(user.getId(), login(username));
    }

    private long insertArticle(Long userId, String title, String author, String extractStatus, String summaryStatus,
                               String fallbackType) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, title, author, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :title, :author, :extractStatus,
                                :summaryStatus, :fallbackType, false, :savedAt, :savedAt)
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("title", title).param("author", author)
                .param("extractStatus", extractStatus).param("summaryStatus", summaryStatus).param("fallbackType", fallbackType)
                .param("savedAt", Timestamp.from(SAVED_AT))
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
