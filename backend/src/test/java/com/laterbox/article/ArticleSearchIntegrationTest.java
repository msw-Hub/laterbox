package com.laterbox.article;

import com.jayway.jsonpath.JsonPath;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.service.AccountInitializer;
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

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 제목·출처 검색(FR-08, PRD 6.2, Task 062, docs/guides/search-scenarios.md). 막는 사고: 남의 글·삭제한 글이 검색되는 것,
 * %·_·\ 가 와일드카드로 동작해 모든 글이 나오는 것, 길이·공백 처리가 어긋나 정상 검색이 400이 되는 것.
 * 읽음 필터(Task 100)와 함께 거는 경우도 여기서 본다. 로그인하지 않은 401과 페이지 나눔 경계는 ArticleListIntegrationTest가 본다.
 */
class ArticleSearchIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";
    private static final Instant BASE = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "Spring            | A2,A1",    // S1 제목이나 출처
            "spring            | A2,A1",    // S2 대소문자 무시
            "example.com       | A7,A5,A1", // S3 출처. 제목이 없는 A5도 찾고 삭제한 A6·남의 글은 빠진다
            "정리              | A1",       // S4 가운데 글자
            "Boot 4            | A1",       // S5 띄어쓰기 그대로
            "트랜잭션 spring   | ",          // S6 단어를 나누지 않는다
            "격리수준          | ",          // S7 본문은 찾지 않는다
            "posts             | ",          // S8 주소 경로는 출처가 아니다
            "Spring Boot 4 정리 | A1",      // S9
            "%                 | A3",       // S15
            "_                 | A4",       // S16
            "100%              | A3",       // S17
            "\\                | A7",       // S18 역슬래시
            "'                 | ",          // S19
            "삭제한            | ",          // S30
            "\"  spring  \"    | A2,A1"     // S25 앞뒤 공백은 지운다
    })
    void 검색어에_맞는_내_글만_최신순으로_나온다(String keyword, String expected) throws Exception {
        // given
        Scenario data = seed();

        // when
        List<String> labels = search(data, data.memberA, keyword);

        // then
        List<String> wanted = new ArrayList<>();
        if (expected != null) {
            wanted = List.of(expected.split(","));
        }
        assertThat(labels).containsExactlyElementsOf(wanted);
    }

    // q와 readStatus를 함께 걸 수 있다(FR-06). 읽은 글은 A2뿐이다
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Spring | UNREAD | A1",             // S32
            "Spring | READ   | A2",             // S33
            "       | UNREAD | A7,A5,A4,A3,A1", // S34
            "       | ALL    | A7,A5,A4,A3,A2,A1" // S34a
    })
    void 읽음_필터는_검색과_함께_걸린다(String keyword, String readStatus, String expected) throws Exception {
        // given
        Scenario data = seed();
        String q = "";
        if (keyword != null) {
            q = keyword;
        }

        // when
        MvcResult result = mockMvc.perform(get("/api/articles").param("q", q).param("readStatus", readStatus)
                        .cookie(data.memberA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(6))
                .andReturn();

        // then: 조건에 맞는 개수도 결과 수와 같다
        List<String> wanted = List.of(expected.split(","));
        assertThat(labelsOf(data, result)).containsExactlyElementsOf(wanted);
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(JsonPath.<Integer>read(body, "$.data.totalElements")).isEqualTo(wanted.size());
    }

    @Test
    void 주인마다_자기_글만_검색되고_개수도_남의_글을_세지_않는다() throws Exception {
        // given
        Scenario data = seed();

        // when, then: 같은 제목이라도 각자 자기 글만(S10~S12)
        assertThat(search(data, data.memberB, "Spring Boot 4 정리")).containsExactly("B1");
        assertThat(search(data, data.admin, "Spring Boot 4 정리 " + data.marker)).containsExactly("M1");
        assertThat(search(data, data.demo, data.marker)).containsExactly("D1");

        // when, then: 조건에 맞는 개수와 내 전체 개수(삭제한 A6 제외) (S14)
        mockMvc.perform(get("/api/articles").param("q", "Spring").cookie(data.memberA))
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(6));

        // when, then: 맞는 글이 없으면 0페이지(S29a)
        mockMvc.perform(get("/api/articles").param("q", "없는낱말").cookie(data.memberA))
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0))
                .andExpect(jsonPath("$.data.unfilteredTotalElements").value(6));
    }

    @Test
    void 검색어는_공백을_지운_뒤_100자까지이고_빈_값은_검색하지_않는다() throws Exception {
        // given
        Scenario data = seed();
        String hundred = "a".repeat(100);

        // when, then: 100자는 받고 101자는 400. 한글도 글자 수로 센다(S20~S22)
        assertStatus(data.memberA, hundred, 200);
        assertStatus(data.memberA, hundred + "a", 400);
        assertStatus(data.memberA, "가".repeat(100), 200);
        assertStatus(data.memberA, "가".repeat(101), 400);

        // when, then: 앞뒤 공백 포함 102자(지우면 100자)는 받고, % 100개는 늘어나도 오류가 없다(S25a, S19a)
        assertStatus(data.memberA, " " + hundred + " ", 200);
        assertStatus(data.memberA, "%".repeat(100), 200);

        // when, then: 빈 값과 공백뿐인 값은 전체 목록(S23, S24, S25b)
        String[] blanks = {"", "  ", " ".repeat(101)};
        for (String blank : blanks) {
            assertThat(search(data, data.memberA, blank)).hasSize(6);
        }

        // when, then: DB가 담지 못하는 NUL 글자는 500이 아니라 400
        assertStatus(data.memberA, "a\u0000b", 400);
    }

    private void assertStatus(Cookie session, String keyword, int expected) throws Exception {
        if (expected == 200) {
            mockMvc.perform(get("/api/articles").param("q", keyword).cookie(session)).andExpect(status().isOk());
            return;
        }
        mockMvc.perform(get("/api/articles").param("q", keyword).cookie(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("q"));
    }

    // 검색해 나온 글을 A1, B1 같은 이름표로 바꿔 순서대로 돌려준다
    private List<String> search(Scenario data, Cookie session, String keyword) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/articles").param("q", keyword).cookie(session))
                .andExpect(status().isOk())
                .andReturn();
        return labelsOf(data, result);
    }

    private List<String> labelsOf(Scenario data, MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Integer> ids = JsonPath.read(body, "$.data.items[*].id");
        List<String> labels = new ArrayList<>();
        for (Integer id : ids) {
            labels.add(data.labels.get(id.longValue()));
        }
        return labels;
    }

    private static class Scenario {
        private final Map<Long, String> labels = new HashMap<>();
        private String marker; // 공용 계정(관리자·데모) 글을 다른 테스트의 글과 구분하는 표식
        private Cookie memberA;
        private Cookie memberB;
        private Cookie admin;
        private Cookie demo;
    }

    // search-scenarios.md 2절의 데이터. 아래로 갈수록 최근에 저장했다
    private Scenario seed() throws Exception {
        Scenario data = new Scenario();
        data.marker = UUID.randomUUID().toString().substring(0, 8);
        Long a = newMember(data, true);
        Long b = newMember(data, false);
        Long admin = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId();
        data.admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        Long demo = userRepository.findByUsername(AccountInitializer.DEMO_USERNAME).orElseThrow().getId();
        data.demo = lastSessionCookie(mockMvc.perform(post("/api/auth/demo")
                .with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN)).andReturn());

        add(data, "A1", a, "Spring Boot 4 정리", "blog.example.com", false, 1);
        add(data, "A2", a, "JPA N+1 문제", "spring.io", true, 2);
        add(data, "A3", a, "100% 이해하는 트랜잭션", "dev.example.org", false, 3);
        add(data, "A4", a, "snake_case vs camelCase", "code.example.net", false, 4);
        add(data, "A5", a, null, "news.example.com", false, 5);
        long deleted = add(data, "A6", a, "Spring 삭제한 글", "blog.example.com", false, 6);
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", deleted).update();
        add(data, "A7", a, "C:\\temp 경로 다루기", "win.example.com", false, 7);
        add(data, "B1", b, "Spring Boot 4 정리", "blog.example.com", false, 8);
        add(data, "B2", b, "Hibernate 팁", "spring.io", true, 9);
        add(data, "M1", admin, "Spring Boot 4 정리 " + data.marker, "blog.example.com", false, 10);
        add(data, "D1", demo, "Spring 데모 샘플 " + data.marker, "demo.example.com", false, 11);

        // A1 본문에만 있는 낱말(S7)
        jdbcClient.sql("INSERT INTO article_contents (article_id, content_html, content_truncated) "
                        + "VALUES (:id, '<p>격리수준</p>', false)")
                .param("id", idOf(data, "A1")).update();
        return data;
    }

    private long idOf(Scenario data, String label) {
        for (Map.Entry<Long, String> entry : data.labels.entrySet()) {
            if (entry.getValue().equals(label)) {
                return entry.getKey();
            }
        }
        throw new IllegalStateException(label);
    }

    private long add(Scenario data, String label, Long userId, String title, String source, boolean isRead, int minute) {
        String url = "https://" + source + "/posts/" + UUID.randomUUID();
        long id = jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, title, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, :source, :title, 'PENDING', 'WAITING', 'NONE', :isRead,
                                :savedAt, :savedAt)
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("source", source).param("title", title)
                .param("isRead", isRead).param("savedAt", Timestamp.from(BASE.plusSeconds(60L * minute)))
                .query(Long.class).single();
        data.labels.put(id, label);
        return id;
    }

    private Long newMember(Scenario data, boolean first) throws Exception {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        if (first) {
            data.memberA = login(username, PASSWORD);
        } else {
            data.memberB = login(username, PASSWORD);
        }
        return user.getId();
    }

    private Cookie login(String username, String password) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return lastSessionCookie(result);
    }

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
