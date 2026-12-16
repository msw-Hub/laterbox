package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleExtractRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.infra.http.FetchError;
import com.laterbox.infra.http.FetchException;
import com.laterbox.infra.http.FetchResult;
import com.laterbox.infra.http.SafeHttpClient;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailedException;
import com.laterbox.job.service.JobFailureService;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.JobResultService;
import com.laterbox.job.service.LeaseRecoveryService;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.worker.JobWorker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 본문 수집 처리기(Task 055). SafeHttpClient만 가짜로 두고 워커 → 처리기 → 결과 반영을 실제로 돌린다.
 * 막는 사고: 파싱한 제목·작성자가 글에 저장되지 않는 것, 수집 실패 이유가 PRD 4.6 오류 유형과 다르게 기록되는 것.
 */
class ExtractJobHandlerIntegrationTest extends IntegrationTestSupport {

    @Autowired JobClaimService jobClaimService;
    @Autowired JobResultService jobResultService;
    @Autowired JobFailureService jobFailureService;
    @Autowired LeaseRecoveryService leaseRecoveryService;
    @Autowired ArticleRepository articleRepository;
    @Autowired ArticleExtractRepository articleExtractRepository;
    @Autowired UserRepository userRepository;
    @Autowired JdbcClient jdbcClient;
    @Autowired TestClock testClock;

    private SafeHttpClient safeHttpClient;
    private ExtractJobHandler handler;
    private JobWorker worker;

    @BeforeEach
    void setUp() {
        // 다른 테스트가 남긴 대기·실행 중 작업이 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status IN ('PENDING', 'PROCESSING')").update();
        safeHttpClient = mock(SafeHttpClient.class);
        handler = new ExtractJobHandler(articleRepository, articleExtractRepository, safeHttpClient, testClock,
                new ContentProperties(200_000));
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("extractJobHandler", handler);
        worker = new JobWorker(jobClaimService, jobResultService, jobFailureService, leaseRecoveryService,
                beanFactory.getBeanProvider(JobHandler.class), testClock);
    }

    @Test
    void 받은_HTML의_제목과_작성자가_글에_저장되고_수집_완료_요약_대기가_된다() throws Exception {
        // given
        long articleId = insertArticle();
        long jobId = insertJob(articleId);
        String html = "<html><head><meta property=\"og:title\" content=\"저장될 제목\">"
                + "<meta name=\"author\" content=\"글쓴이\"></head><body><p>본문</p></body></html>";
        when(safeHttpClient.fetch(anyString())).thenReturn(
                new FetchResult("https://example.com/final", html.getBytes(StandardCharsets.UTF_8), null));

        // when
        worker.runOnce(JobType.EXTRACT);

        // then
        Map<String, Object> row = jdbcClient.sql(
                "SELECT title, author, source, extract_status, summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query().singleRow();
        assertThat(row.get("title")).isEqualTo("저장될 제목");
        assertThat(row.get("author")).isEqualTo("글쓴이");
        assertThat(row.get("source")).isEqualTo("example.com"); // 출처는 저장 때 값 그대로
        assertThat(row.get("extract_status")).isEqualTo("COMPLETED");
        assertThat(row.get("summary_status")).isEqualTo("PENDING");
        assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
    }

    @Test
    void 수집_실패는_오류_유형_이름과_Retry_After를_그대로_넘기고_실패_처리에_기록된다() throws Exception {
        // given: 429 + Retry-After
        long articleId = insertArticle();
        long jobId = insertJob(articleId);
        when(safeHttpClient.fetch(anyString())).thenThrow(
                new FetchException(FetchError.HTTP_429, "상태 429", "120", null));

        // when: 처리기를 직접 불러 예외 내용을 확인한다
        ClaimedJob claimed = new ClaimedJob(jobId, articleId, JobType.EXTRACT, UUID.randomUUID(), 1,
                Instant.now(), "AUTO");
        assertThatThrownBy(() -> handler.handle(claimed))
                .isInstanceOfSatisfying(JobFailedException.class, e -> {
                    assertThat(e.getErrorType()).isEqualTo("HTTP_429");
                    assertThat(e.getRetryAfter()).isEqualTo("120");
                });

        // when: 워커로 돌리면 오류 유형이 작업에 기록된다
        worker.runOnce(JobType.EXTRACT);

        // then
        assertThat(jdbcClient.sql("SELECT error_type FROM jobs WHERE id = :id").param("id", jobId)
                .query(String.class).single()).isEqualTo("HTTP_429");
        assertThat(jdbcClient.sql("SELECT extract_status FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single()).isEqualTo("PENDING");
    }

    @Test
    void 정제_후_본문이_비면_EMPTY_CONTENT가_작업에_기록되고_글은_수집_대기로_남는다() throws Exception {
        // given: 스크립트와 이미지뿐이라 정제하면 글자가 남지 않는 페이지
        long articleId = insertArticle();
        long jobId = insertJob(articleId);
        String html = "<html><body><script>alert(1)</script><img src=\"a.png\"></body></html>";
        when(safeHttpClient.fetch(anyString())).thenReturn(
                new FetchResult("https://example.com/final", html.getBytes(StandardCharsets.UTF_8), null));

        // when
        worker.runOnce(JobType.EXTRACT);

        // then
        assertThat(jdbcClient.sql("SELECT error_type FROM jobs WHERE id = :id").param("id", jobId)
                .query(String.class).single()).isEqualTo("EMPTY_CONTENT");
        assertThat(jdbcClient.sql("SELECT extract_status FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single()).isEqualTo("PENDING");
    }

    private long insertArticle() {
        String username = "e" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long userId = userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now())).getId();
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', 'PENDING', 'WAITING', 'NONE', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).query(Long.class).single();
    }

    private long insertJob(long articleId) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'EXTRACT', 'PENDING', 'AUTO', 0, :now, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("now", Timestamp.from(testClock.instant()))
                .query(Long.class).single();
    }

    private String jobStatus(long jobId) {
        return jdbcClient.sql("SELECT status FROM jobs WHERE id = :id").param("id", jobId).query(String.class).single();
    }
}
