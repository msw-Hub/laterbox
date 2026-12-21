package com.laterbox.management;

import com.laterbox.article.domain.repository.ArticleContentRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.article.service.SummarizeJobHandler;
import com.laterbox.global.security.AdminPort;
import com.laterbox.infra.ollama.OllamaClient;
import com.laterbox.infra.ollama.OllamaProperties;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobClaimRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.service.CircuitBreakerService;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailureService;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.JobResultService;
import com.laterbox.job.service.LeaseRecoveryService;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.worker.JobWorker;
import jakarta.servlet.http.Cookie;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리 API: 작업 큐 상태 조회와 수동 AI 요약 실행(Task 070, docs/API.md 20·21번).
 * 막는 사고: 작업이 두 개 생기거나 시도 횟수가 초기화되는 것, 실행 중 작업을 건드리는 것,
 * 요약할 수 없는 글을 예약하는 것, 이용 중지 회원의 작업이 실행되거나 대기 수에 섞이는 것,
 * 시간대 밖에서 수동 실행이 끝까지 처리되지 않는 것, 로그인·CSRF 없이 실행되는 것.
 */
class AdminQueueIntegrationTest extends IntegrationTestSupport {

    private static final String ADMIN_ORIGIN = "http://localhost:8081";
    private static final String PUBLIC_ORIGIN = "http://localhost:8080";

    @Autowired MockMvc mockMvc;
    @Autowired AdminPort adminPort;
    @Autowired UserRepository userRepository;
    @Autowired JdbcClient jdbcClient;
    @Autowired TestClock testClock;
    @Autowired JobClaimService jobClaimService;
    @Autowired JobResultService jobResultService;
    @Autowired JobFailureService jobFailureService;
    @Autowired LeaseRecoveryService leaseRecoveryService;
    @Autowired JobClaimRepository jobClaimRepository;
    @Autowired CircuitBreakerService circuitBreakerService;
    @Autowired ArticleRepository articleRepository;
    @Autowired ArticleContentRepository articleContentRepository;
    @Autowired ArticleSummaryRepository articleSummaryRepository;

    @LocalServerPort
    int publicPort;

    private Cookie adminSession; // 관리 포트에서 로그인한 관리자 세션

    @BeforeEach
    void setUp() throws Exception {
        // 개수를 정확히 확인하려고 다른 테스트가 남긴 작업을 비운다
        jdbcClient.sql("DELETE FROM jobs").update();
        adminSession = login(post("/internal/auth/login").with(onAdminPort()), ADMIN_ORIGIN);
    }

    @Test
    void 대기_작업이_있으면_새로_만들지_않고_지금_수동_실행으로_바꾼다() throws Exception {
        // given: 세 번 실패하고 한 시간 뒤 재시도를 기다리는 자동 작업
        long articleId = insertArticle(newUser(), "COMPLETED", "PENDING");
        long jobId = insertJob(articleId, "SUMMARIZE", "PENDING", 3, null);
        jdbcClient.sql("UPDATE jobs SET next_retry_at = :at WHERE id = :id")
                .param("at", Timestamp.from(testClock.instant().plus(Duration.ofHours(1))))
                .param("id", jobId).update();

        // when, then
        summarize(articleId)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.articleId").value(articleId))
                .andExpect(jsonPath("$.data.jobId").value(jobId))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.runMode").value("MANUAL"))
                .andExpect(jsonPath("$.data.paused").value(false));
        Map<String, Object> job = job(jobId);
        assertThat(job.get("run_mode")).isEqualTo("MANUAL");
        assertThat(job.get("attempt_count")).isEqualTo(3);
        assertThat(((Timestamp) job.get("next_retry_at")).toInstant()).isEqualTo(testClock.instant());
        assertThat(jobCount(articleId)).isEqualTo(1);
    }

    @Test
    void 실행_중이면_200이고_이용_중지여도_아무것도_바꾸지_않는다() throws Exception {
        // given: 실행 중에 주인이 이용 중지됐다
        long userId = newUser();
        long articleId = insertArticle(userId, "COMPLETED", "PROCESSING");
        long jobId = insertJob(articleId, "SUMMARIZE", "PROCESSING", 1, null);
        setUserStatus(userId, "SUSPENDED");
        Map<String, Object> before = job(jobId);

        // when, then
        summarize(articleId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobId").value(jobId))
                .andExpect(jsonPath("$.data.status").value("PROCESSING"))
                .andExpect(jsonPath("$.data.runMode").value("AUTO"))
                .andExpect(jsonPath("$.data.paused").value(false));
        assertThat(job(jobId)).isEqualTo(before);
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/PROCESSING");
    }

    @ParameterizedTest
    @CsvSource({"FAILED, FAILED", "COMPLETED, COMPLETED"})
    void 살아_있는_작업이_없으면_실패_재실행과_재요약_모두_새_수동_작업을_만든다(String summaryStatus, String oldJobStatus)
            throws Exception {
        // given
        long articleId = insertArticle(newUser(), "COMPLETED", summaryStatus);
        long oldJob = insertJob(articleId, "SUMMARIZE", oldJobStatus, 4, null);

        // when
        summarize(articleId).andExpect(status().isAccepted()).andExpect(jsonPath("$.data.paused").value(false));

        // then: 옛 작업은 그대로 두고 새 작업이 생기며 글은 AI 요약 대기가 된다
        Map<String, Object> created = jdbcClient.sql("SELECT * FROM jobs WHERE article_id = :id AND id <> :old")
                .param("id", articleId).param("old", oldJob).query().singleRow();
        assertThat(created.get("status")).isEqualTo("PENDING");
        assertThat(created.get("run_mode")).isEqualTo("MANUAL");
        assertThat(created.get("attempt_count")).isEqualTo(0);
        assertThat(job(oldJob).get("status")).isEqualTo(oldJobStatus);
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/PENDING");
    }

    @ParameterizedTest
    @CsvSource({
            "PENDING, WAITING, false, 409, ARTICLE_NOT_SUMMARIZABLE",
            "PROCESSING, WAITING, false, 409, ARTICLE_NOT_SUMMARIZABLE",
            "FAILED, NOT_AVAILABLE, false, 409, ARTICLE_NOT_SUMMARIZABLE",
            "COMPLETED, COMPLETED, true, 404, ARTICLE_NOT_FOUND"
    })
    void 수집이_끝나지_않은_글은_409이고_삭제한_글은_404이며_작업을_만들지_않는다(
            String extractStatus, String summaryStatus, boolean deleted, int code, String errorCode) throws Exception {
        long articleId = insertArticle(newUser(), extractStatus, summaryStatus);
        if (deleted) {
            delete(articleId);
        }

        summarize(articleId).andExpect(status().is(code)).andExpect(jsonPath("$.errorCode").value(errorCode));

        assertThat(jobCount(articleId)).isZero();
    }

    @Test
    void 이용_중지_회원의_글은_멈춤으로_예약되고_다시_허용한_뒤에_가져간다() throws Exception {
        // given
        long userId = newUser();
        long articleId = insertArticle(userId, "COMPLETED", "PENDING");
        setUserStatus(userId, "SUSPENDED");

        // when, then
        summarize(articleId)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.paused").value(true));
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "w1")).isEmpty();

        setUserStatus(userId, "APPROVED");
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "w1").orElseThrow().articleId()).isEqualTo(articleId);
    }

    @Test
    void 작업이_없으면_모든_칸이_0이고_회로_차단은_닫혀_있다() throws Exception {
        readStatus()
                .andExpect(jsonPath("$.data.countsByTypeAndStatus", aMapWithSize(2)))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.EXTRACT", aMapWithSize(5)))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.SUMMARIZE", aMapWithSize(5)))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.SUMMARIZE.PENDING").value(0))
                .andExpect(jsonPath("$.data.pausedBySuspensionCounts.EXTRACT").value(0))
                .andExpect(jsonPath("$.data.pausedBySuspensionCounts.SUMMARIZE").value(0))
                .andExpect(jsonPath("$.data.failedCountsByErrorType", aMapWithSize(14)))
                .andExpect(jsonPath("$.data.failedCountsByErrorType.MODEL_TIMEOUT").value(0))
                .andExpect(jsonPath("$.data.circuitBreaker.open").value(false))
                .andExpect(jsonPath("$.data.circuitBreaker.openUntil").value(nullValue()));
    }

    @Test
    void 멈춘_작업과_삭제된_글은_대기에_섞이지_않고_실패_유형과_차단_시각이_나온다() throws Exception {
        // given: 승인 회원의 대기 1, 중지 회원의 대기 1과 완료 1, 삭제된 글의 대기 1
        long active = newUser();
        long suspended = newUser();
        insertJob(insertArticle(active, "COMPLETED", "PENDING"), "SUMMARIZE", "PENDING", 0, null);
        insertJob(insertArticle(suspended, "COMPLETED", "PENDING"), "SUMMARIZE", "PENDING", 0, null);
        insertJob(insertArticle(suspended, "COMPLETED", "COMPLETED"), "SUMMARIZE", "COMPLETED", 1, null);
        long deleted = insertArticle(active, "PENDING", "WAITING");
        insertJob(deleted, "EXTRACT", "PENDING", 0, null);
        delete(deleted);
        setUserStatus(suspended, "SUSPENDED");
        // 최종 실패 2건(유형 있음 1, 없음 1)과 재시도 대기 중의 오류 1건
        insertJob(insertArticle(active, "FAILED", "NOT_AVAILABLE"), "EXTRACT", "FAILED", 1, "SSRF_BLOCKED");
        insertJob(insertArticle(active, "COMPLETED", "FAILED"), "SUMMARIZE", "FAILED", 4, null);
        insertJob(insertArticle(active, "PENDING", "WAITING"), "EXTRACT", "PENDING", 1, "HTTP_5XX");
        // 요약 회로 차단 중
        Instant now = testClock.instant();
        circuitBreakerService.openSummary("MODEL_TIMEOUT", now);
        OffsetDateTime openUntil = now.plus(Duration.ofMinutes(10)).truncatedTo(ChronoUnit.SECONDS)
                .atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();

        // when, then
        MvcResult result = readStatus()
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.SUMMARIZE.PENDING").value(1))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.SUMMARIZE.COMPLETED").value(1))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.SUMMARIZE.FAILED").value(1))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.EXTRACT.PENDING").value(1))
                .andExpect(jsonPath("$.data.countsByTypeAndStatus.EXTRACT.FAILED").value(1))
                .andExpect(jsonPath("$.data.pausedBySuspensionCounts.SUMMARIZE").value(1))
                .andExpect(jsonPath("$.data.pausedBySuspensionCounts.EXTRACT").value(0))
                .andExpect(jsonPath("$.data.failedCountsByErrorType.SSRF_BLOCKED").value(1))
                .andExpect(jsonPath("$.data.failedCountsByErrorType.HTTP_5XX").value(0))
                .andExpect(jsonPath("$.data.circuitBreaker.open").value(true))
                .andReturn();
        String actual = JsonMapper.builder().build().readTree(result.getResponse().getContentAsString())
                .path("data").path("circuitBreaker").path("openUntil").asString();
        assertThat(actual).endsWith("+09:00").doesNotContain(".");
        assertThat(OffsetDateTime.parse(actual)).isEqualTo(openUntil);
    }

    @Test
    void 일괄_처리_시간대_밖에서도_수동_실행한_요약은_완료된다() throws Exception {
        // given: 지금이 빠진 시간대를 쓰는 워커와 가짜 Ollama
        long articleId = insertArticle(newUser(), "COMPLETED", "PENDING");
        long jobId = insertJob(articleId, "SUMMARIZE", "PENDING", 0, null);
        BatchWindow outside = new BatchWindow(LocalTime.of(1, 0), LocalTime.of(2, 0));
        if (outside.contains(testClock.instant())) {
            outside = new BatchWindow(LocalTime.of(3, 0), LocalTime.of(4, 0));
        }
        JobClaimService claimService = new JobClaimService(jobClaimRepository, outside, circuitBreakerService,
                testClock);

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            JobWorker worker = summaryWorker(claimService, server);
            assertThat(worker.runOnce(JobType.SUMMARIZE)).isFalse(); // 자동 작업은 가져가지 않는다

            // when
            summarize(articleId).andExpect(status().isAccepted());
            enqueueAnswer(server);
            assertThat(worker.runOnce(JobType.SUMMARIZE)).isTrue();
        }

        // then
        assertThat(job(jobId).get("status")).isEqualTo("COMPLETED");
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/COMPLETED");
    }

    @Test
    void 수동_실행은_관리_포트의_로그인과_CSRF가_없으면_거절한다() throws Exception {
        // given
        long articleId = insertArticle(newUser(), "COMPLETED", "PENDING");
        String path = "/internal/articles/" + articleId + "/summarize";
        Cookie publicSession = login(post("/api/auth/login"), PUBLIC_ORIGIN);

        // when, then: 로그인하지 않음, 공개 포트에서 만든 세션
        mockMvc.perform(post(path).with(onAdminPort()).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ADMIN_ORIGIN))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(path).with(onAdminPort()).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ADMIN_ORIGIN).cookie(publicSession))
                .andExpect(status().isUnauthorized());

        // when, then: CSRF 토큰 없음
        mockMvc.perform(post(path).with(onAdminPort()).header("Origin", ADMIN_ORIGIN).cookie(adminSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("CSRF_INVALID"));

        // when, then: 숫자가 아닌 글 ID는 400이다
        mockMvc.perform(post("/internal/articles/abc/summarize").with(onAdminPort())
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", ADMIN_ORIGIN).cookie(adminSession))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // when, then: 공개 포트에는 경로가 없다
        mockMvc.perform(post(path).with(onPort(publicPort)).with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", PUBLIC_ORIGIN).cookie(publicSession))
                .andExpect(status().isNotFound());
        assertThat(jobCount(articleId)).isZero();
    }

    private ResultActions summarize(long articleId) throws Exception {
        return mockMvc.perform(post("/internal/articles/" + articleId + "/summarize").with(onAdminPort())
                .with(CsrfSupport.validToken(mockMvc)).header("Origin", ADMIN_ORIGIN).cookie(adminSession));
    }

    private ResultActions readStatus() throws Exception {
        return mockMvc.perform(get("/internal/jobs/status").with(onAdminPort()).cookie(adminSession))
                .andExpect(status().isOk());
    }

    // 관리자로 로그인해 세션 쿠키를 돌려준다. 한 응답에 SESSION 쿠키가 둘 올 수 있어 마지막 것을 쓴다
    private Cookie login(MockHttpServletRequestBuilder request, String origin) throws Exception {
        MvcResult result = mockMvc.perform(request.with(CsrfSupport.validToken(mockMvc)).header("Origin", origin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        assertThat(last).as("SESSION 쿠키").isNotNull();
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }

    private RequestPostProcessor onAdminPort() {
        return onPort(adminPort.actualPort());
    }

    // MockMvc 요청을 정한 포트로 들어온 것처럼 만든다
    private RequestPostProcessor onPort(int port) {
        return request -> {
            request.setLocalPort(port);
            request.setServerPort(port);
            return request;
        };
    }

    private JobWorker summaryWorker(JobClaimService claimService, MockWebServer server) {
        String baseUrl = "http://" + server.getHostName() + ":" + server.getPort();
        OllamaProperties properties = new OllamaProperties(baseUrl, "test-model", Duration.ofSeconds(10),
                8192, 512, 1000, 0.2);
        SummarizeJobHandler handler = new SummarizeJobHandler(articleRepository, articleContentRepository,
                articleSummaryRepository, new OllamaClient(properties), properties, testClock);
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("summarizeJobHandler", handler);
        return new JobWorker(claimService, jobResultService, jobFailureService, leaseRecoveryService,
                beanFactory.getBeanProvider(JobHandler.class), testClock);
    }

    private void enqueueAnswer(MockWebServer server) {
        JsonMapper mapper = JsonMapper.builder().build();
        String content = mapper.writeValueAsString(
                Map.of("lines", List.of("첫째", "둘째", "셋째"), "keywords", List.of("a", "b", "c")));
        String body = mapper.writeValueAsString(Map.of(
                "message", Map.of("role", "assistant", "content", content),
                "done", true, "done_reason", "stop", "prompt_eval_count", 120, "eval_count", 45));
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json; charset=utf-8")
                .body(body).build());
    }

    private long newUser() {
        String username = "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER, UserStatus.APPROVED,
                Instant.now())).getId();
    }

    private void setUserStatus(long userId, String userStatus) {
        jdbcClient.sql("UPDATE users SET status = :status WHERE id = :id")
                .param("status", userStatus).param("id", userId).update();
    }

    private long insertArticle(long userId, String extractStatus, String summaryStatus) {
        String url = "https://example.com/" + UUID.randomUUID();
        long articleId = jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :extract, :summary, 'NONE', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("extract", extractStatus)
                .param("summary", summaryStatus)
                .query(Long.class).single();
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary)
                        VALUES (:id, '<p>본문</p>', false, '대체 요약')
                        """).param("id", articleId).update();
        return articleId;
    }

    // 자동 실행 작업 하나를 정한 상태로 만든다. 실행 중 상태의 제약 때문에 점유 정보를 늘 채운다
    private long insertJob(long articleId, String jobType, String jobStatus, int attemptCount, String errorType) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          worker_id, lock_token, lease_until, error_type, created_at, updated_at)
                        VALUES (:articleId, :type, :status, 'AUTO', :attempt, :now,
                                'w0', :token, :now, :errorType, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType).param("status", jobStatus)
                .param("attempt", attemptCount)
                .param("now", Timestamp.from(testClock.instant()))
                .param("token", UUID.randomUUID())
                .param("errorType", errorType)
                .query(Long.class).single();
    }

    private Map<String, Object> job(long jobId) {
        return jdbcClient.sql("SELECT * FROM jobs WHERE id = :id").param("id", jobId).query().singleRow();
    }

    private long jobCount(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id")
                .param("id", articleId).query(Long.class).single();
    }

    private String articleStatus(long articleId) {
        return jdbcClient.sql("SELECT extract_status || '/' || summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }

    private void delete(long articleId) {
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();
    }
}
