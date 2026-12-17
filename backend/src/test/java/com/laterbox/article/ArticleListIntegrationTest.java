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
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 글 목록(FR-06, PRD 6.2, Task 060, DEVLOG Task 054 시나리오 S26~S29a). 막는 사고:
 * 남의 글·삭제한 글이 목록에 나오는 것, 순서가 섞이는 것, 페이지 계산이 어긋나거나(0건, 경계, 큰 page 값의 넘침)
 * 잘못된 page·size가 조용히 고쳐져 200으로 나가는 것, 시각이 +09:00이 아닌 형식으로 나가는 것.
 */
class ArticleListIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";
    private static final Instant BASE = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 글_25개는_기본_20개씩_두_페이지로_나뉘고_최신순이다() throws Exception {
        // given: 1분 간격으로 저장한 글 25개(n이 클수록 최신)
        Member member = newMember();
        for (int n = 1; n <= 25; n++) {
            insertArticle(member.id(), "글 " + n, BASE.plusSeconds(60L * n), false);
        }

        // when, then: 첫 페이지 (S27)
        mockMvc.perform(get("/api/articles").cookie(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(20)))
                .andExpect(jsonPath("$.data.items[0].title").value("글 25"))
                .andExpect(jsonPath("$.data.items[19].title").value("글 6"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(25))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(25))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.hasPrevious").value(false));

        // when, then: 두 번째 페이지
        mockMvc.perform(get("/api/articles").param("page", "1").cookie(member.session()))
                .andExpect(jsonPath("$.data.items", hasSize(5)))
                .andExpect(jsonPath("$.data.items[4].title").value("글 1"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.hasPrevious").value(true));

        // when, then: 딱 나누어떨어지는 경계. 25개를 5개씩이면 5페이지이고 마지막(page 4)에서 다음이 없다
        mockMvc.perform(get("/api/articles").param("page", "4").param("size", "5").cookie(member.session()))
                .andExpect(jsonPath("$.data.items", hasSize(5)))
                .andExpect(jsonPath("$.data.totalPages").value(5))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    void 저장_시각이_같으면_id가_큰_글이_먼저다() throws Exception {
        // given: 같은 시각에 저장한 글 둘 (S26)
        Member member = newMember();
        long first = insertArticle(member.id(), "먼저 넣은 글", BASE, false);
        long second = insertArticle(member.id(), "나중에 넣은 글", BASE, false);

        // when, then
        mockMvc.perform(get("/api/articles").cookie(member.session()))
                .andExpect(jsonPath("$.data.items[0].id").value(second))
                .andExpect(jsonPath("$.data.items[1].id").value(first));
    }

    @Test
    void 남의_글과_삭제한_글은_나오지_않고_항목_값은_계약대로다() throws Exception {
        // given: 내 글 2개(수집 전 하나, AI 요약 끝난 읽은 글 하나), 내가 지운 글 1개, 남의 글 1개
        Member me = newMember();
        Member other = newMember();
        long pending = insertArticle(me.id(), null, BASE, false);
        long done = insertArticle(me.id(), "요약 끝난 글", BASE.plusSeconds(60), true);
        jdbcClient.sql("UPDATE articles SET extract_status = 'COMPLETED', summary_status = 'COMPLETED' WHERE id = :id")
                .param("id", done).update();
        jdbcClient.sql("INSERT INTO article_summaries (article_id, line1, line2, line3, is_partial, created_at) "
                        + "VALUES (:id, '첫째', '둘째', '셋째', false, now())")
                .param("id", done).update();
        long deleted = insertArticle(me.id(), "지운 글", BASE.plusSeconds(120), false);
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", deleted).update();
        insertArticle(other.id(), "남의 글", BASE.plusSeconds(180), false);

        // when, then: 내 글 2개만. 시각은 +09:00 문자열, 수집 전 제목은 null, AI 요약이 끝나면 summaryType AI
        mockMvc.perform(get("/api/articles").cookie(me.session()))
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(done))
                .andExpect(jsonPath("$.data.items[0].savedAt").value("2026-12-01T09:01:00+09:00"))
                .andExpect(jsonPath("$.data.items[0].isRead").value(true))
                .andExpect(jsonPath("$.data.items[0].summaryStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.items[0].summaryType").value("AI"))
                .andExpect(jsonPath("$.data.items[0].tags", hasSize(0)))
                .andExpect(jsonPath("$.data.items[1].id").value(pending))
                .andExpect(jsonPath("$.data.items[1].title").doesNotExist())
                .andExpect(jsonPath("$.data.items[1].originalUrl").isString())
                .andExpect(jsonPath("$.data.items[1].source").value("example.com"))
                .andExpect(jsonPath("$.data.items[1].savedAt", endsWith("+09:00")))
                .andExpect(jsonPath("$.data.items[1].isRead").value(false))
                .andExpect(jsonPath("$.data.items[1].extractStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.items[1].summaryType").value("NONE"));
    }

    @Test
    void 글이_없으면_빈_목록에_0페이지이고_마지막을_넘은_page도_빈_목록이다() throws Exception {
        // given: 글이 없는 회원과 글 1개인 회원
        Member empty = newMember();
        Member one = newMember();
        insertArticle(one.id(), "하나", BASE, false);

        // when, then: 0건 (S29a의 페이지 부분)
        mockMvc.perform(get("/api/articles").cookie(empty.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)))
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.hasPrevious").value(false));

        // when, then: 마지막 페이지를 넘음 (S29), int 최댓값 page에서도 넘침 없이 빈 목록
        String[] pages = {"9", "2147483647"};
        for (String page : pages) {
            mockMvc.perform(get("/api/articles").param("page", page).param("size", "50").cookie(one.session()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items", hasSize(0)))
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.hasNext").value(false))
                    .andExpect(jsonPath("$.data.hasPrevious").value(true));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "size, 50,         200",
            "size, 1,          200",
            "size, 51,         400",
            "size, 0,          400",
            "size, abc,        400",
            "page, -1,         400",
            "page, abc,        400",
            "page, 2147483648, 400"
    })
    void 잘못된_page와_size는_조용히_고치지_않고_400이다(String name, String value, int expected) throws Exception {
        // given (S28)
        Member member = newMember();

        // when, then
        if (expected == 200) {
            mockMvc.perform(get("/api/articles").param(name, value).cookie(member.session()))
                    .andExpect(status().isOk());
        } else {
            mockMvc.perform(get("/api/articles").param(name, value).cookie(member.session()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(name));
        }
    }

    @Test
    void 검색어가_있어도_잘못된_size는_400이다() throws Exception {
        Member member = newMember();
        mockMvc.perform(get("/api/articles").param("q", "Spring").param("size", "51").cookie(member.session()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("size"));
    }

    @Test
    void 로그인하지_않으면_401이다() throws Exception {
        // 401 응답 본문(errorCode)은 오류 페이지 경로로 만들어져 MockMvc에서는 비어 있다. 본문은 AuthIntegrationTest가 실제 HTTP로 본다
        mockMvc.perform(get("/api/articles"))
                .andExpect(status().isUnauthorized());
    }

    private record Member(Long id, Cookie session) {
    }

    private Member newMember() throws Exception {
        String username = "l" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        return new Member(user.getId(), login(username));
    }

    private long insertArticle(Long userId, String title, Instant savedAt, boolean isRead) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, title, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :title, 'PENDING', 'WAITING', 'NONE', :isRead,
                                :savedAt, :savedAt)
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("title", title).param("isRead", isRead)
                .param("savedAt", Timestamp.from(savedAt))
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
