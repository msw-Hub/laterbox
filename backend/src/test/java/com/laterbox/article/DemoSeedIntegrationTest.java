package com.laterbox.article;

import com.laterbox.article.service.DemoArticleCatalog;
import com.laterbox.article.service.DemoArticleSeedService;
import com.laterbox.article.service.model.DemoArticle;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.service.AccountInitializer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 데모로 둘러볼 예시 글이 비어 있거나, 서버를 다시 켤 때마다 같은 글이 또 들어가거나,
 * 관리자 목록에 데모 글이 섞이는 사고를 막는다(PRD 2장 데모 데이터, ROADMAP Task 075).
 * 예시 글은 서버가 켜질 때(AccountInitializer) 이미 들어가 있다.
 */
class DemoSeedIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처

    @Autowired MockMvc mockMvc;
    @Autowired JdbcClient jdbcClient;
    @Autowired UserRepository userRepository;
    @Autowired DemoArticleSeedService demoArticleSeedService;

    @Test
    void 서버가_켜지면_상태별_예시_글이_모두_들어가고_다시_넣어도_늘지_않는다() {
        // given: 서버가 켜질 때 한 번 넣었다
        Long demoUserId = userRepository.findByUsername(AccountInitializer.DEMO_USERNAME).orElseThrow().getId();

        // when: 서버를 다시 켠 것처럼 한 번 더 넣는다
        int inserted = demoArticleSeedService.seed(demoUserId);

        // then: 새로 들어간 글이 없고, PRD 4.2의 상태 조합 7가지가 모두 한 번씩 이상 있다
        assertThat(inserted).isZero();
        List<String> statusPairs = jdbcClient.sql("""
                        SELECT extract_status || '/' || summary_status FROM articles
                         WHERE user_id = :userId AND original_url IN (:urls) AND deleted_at IS NULL
                        """)
                .param("userId", demoUserId)
                .param("urls", catalogUrls())
                .query(String.class)
                .list();
        assertThat(statusPairs).containsExactlyInAnyOrder(
                "COMPLETED/COMPLETED", "COMPLETED/COMPLETED", "COMPLETED/COMPLETED",
                "COMPLETED/PENDING", "COMPLETED/PROCESSING", "COMPLETED/FAILED",
                "PROCESSING/WAITING", "PENDING/WAITING", "FAILED/NOT_AVAILABLE");
    }

    @Test
    void 데모_목록에서는_예시_글을_찾고_태그로_거를_수_있지만_관리자_목록에는_나오지_않는다() throws Exception {
        // given
        Cookie demo = lastSessionCookie(mockMvc.perform(post("/api/auth/demo")
                .with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN)).andReturn());
        Cookie admin = loginAsAdmin();

        // when, then: 데모는 "보안" 태그로 예시 글 두 개를 거른다
        mockMvc.perform(get("/api/articles").param("tag", "보안").cookie(demo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // when, then: 같은 제목을 데모는 찾고 관리자는 찾지 못한다
        mockMvc.perform(get("/api/articles").param("q", "SKIP LOCKED").cookie(demo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
        mockMvc.perform(get("/api/articles").param("q", "SKIP LOCKED").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // 예시 글의 원문 주소 목록
    private List<String> catalogUrls() {
        List<String> urls = new ArrayList<>();
        for (DemoArticle sample : DemoArticleCatalog.all()) {
            urls.add(sample.url());
        }
        return urls;
    }

    private Cookie loginAsAdmin() throws Exception {
        String body = "{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return lastSessionCookie(result);
    }

    // 응답의 Set-Cookie 가운데 마지막 SESSION 값을 쿠키로 만든다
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
