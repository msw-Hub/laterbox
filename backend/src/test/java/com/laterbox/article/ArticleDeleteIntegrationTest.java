package com.laterbox.article;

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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 글 삭제(FR-09, PRD 4.4, Task 059). 막는 사고: 지운 글이 읽히거나 지운 글의 대기 작업이 계속 실행되는 것,
 * 실행 중인 작업을 삭제가 직접 바꿔 결과 반영 경로(fencing)와 어긋나는 것, 이미 지운 글을 다시 지우면 200이 나는 것.
 * 남의 글 삭제(IDOR)는 ArticleIdorIntegrationTest, 데모 403은 DemoReadOnlyIntegrationTest가 본다.
 */
class ArticleDeleteIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired ArticleRepository articleRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;

    @Test
    void 삭제하면_읽히지_않고_대기_작업만_취소되며_다시_지우면_404다() throws Exception {
        // given: 회원의 글 하나에 대기 중인 수집 작업과 실행 중인 요약 작업이 있다
        String username = "m" + UUID.randomUUID().toString().substring(0, 12);
        User member = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        Cookie session = login(username);
        String url = "https://example.com/" + UUID.randomUUID();
        long articleId = articleRepository.save(Article.create(member.getId(), url, url, "example.com", Instant.now())).getId();
        long pendingJobId = insertJob(articleId, "EXTRACT", "PENDING");
        long processingJobId = insertJob(articleId, "SUMMARIZE", "PROCESSING");

        // when: 삭제
        mockMvc.perform(delete("/api/articles/" + articleId).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());

        // then: 삭제 시각이 찍히고 읽기는 404
        assertThat(articleRepository.findById(articleId).orElseThrow().getDeletedAt()).isNotNull();
        mockMvc.perform(get("/api/articles/" + articleId).cookie(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"));

        // then: 대기 작업은 삭제 취소, 실행 중 작업은 그대로(결과 반영 때 삭제를 보고 취소된다, PRD 4.4)
        assertThat(jobState(pendingJobId)).isEqualTo("CANCELLED/CANCELLED_BY_DELETE");
        assertThat(jobState(processingJobId)).isEqualTo("PROCESSING/-");

        // then: 이미 지운 글을 다시 지우면 404
        mockMvc.perform(delete("/api/articles/" + articleId).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"));
    }

    private long insertJob(long articleId, String type, String jobStatus) {
        // 실행 중 작업은 소유자 값이 있어야 한다(ck_jobs_processing_owner)
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          worker_id, lock_token, lease_until, created_at, updated_at)
                        VALUES (:articleId, :type, :status, 'AUTO', 0, now(),
                                CASE WHEN :status = 'PROCESSING' THEN 'worker-1' END,
                                CASE WHEN :status = 'PROCESSING' THEN gen_random_uuid() END,
                                CASE WHEN :status = 'PROCESSING' THEN now() + interval '10 minutes' END,
                                now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", type).param("status", jobStatus)
                .query(Long.class).single();
    }

    private String jobState(long jobId) {
        return jdbcClient.sql("SELECT status || '/' || coalesce(error_type, '-') FROM jobs WHERE id = :id")
                .param("id", jobId).query(String.class).single();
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
