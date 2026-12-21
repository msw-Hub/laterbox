package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleExtractRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.infra.http.FetchError;
import com.laterbox.infra.http.FetchException;
import com.laterbox.infra.http.FetchResult;
import com.laterbox.infra.http.SafeHttpClient;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.CompletionOutcome;
import com.laterbox.job.service.ResultWriter;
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
import org.springframework.dao.DataIntegrityViolationException;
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
                + "<meta name=\"description\" content=\"  한 줄 소개  \">"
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
        // 본문·대체 요약 저장, 종류, SUMMARIZE 작업 1건(PRD 4.1(3))
        assertThat(fallbackType(articleId)).isEqualTo("META_DESCRIPTION");
        Map<String, Object> content = contentRow(articleId);
        assertThat(content.get("content_html")).isEqualTo("<p>본문</p>");
        assertThat(content.get("content_truncated")).isEqualTo(false);
        assertThat(content.get("fallback_summary")).isEqualTo("한 줄 소개");
        assertThat(summarizeJobCount(articleId)).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT status || '/' || run_mode || '/' || attempt_count FROM jobs "
                + "WHERE article_id = :id AND job_type = 'SUMMARIZE'").param("id", articleId)
                .query(String.class).single()).isEqualTo("PENDING/AUTO/0");
    }

    @Test
    void 저장_중간에_실패하면_본문_상태_제목_작업이_모두_그대로_되돌아간다() throws Exception {
        // given: 같은 글에 살아 있는 SUMMARIZE 작업이 이미 있어 마지막 단계(SUMMARIZE 생성)가 유니크 위반으로 실패한다
        long articleId = insertArticle();
        long jobId = insertJob(articleId);
        jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'SUMMARIZE', 'PENDING', 'AUTO', 0, now(), now(), now())
                        """).param("articleId", articleId).update();
        when(safeHttpClient.fetch(anyString())).thenReturn(new FetchResult("https://example.com/final",
                "<html><head><title>제목</title></head><body><p>본문</p></body></html>"
                        .getBytes(StandardCharsets.UTF_8), null));

        ClaimedJob job = jobClaimService.claim(JobType.EXTRACT, "test-worker").orElseThrow();
        ResultWriter writer = handler.handle(job);

        // when & then: 예상한 제약(살아 있는 작업 중복 금지) 위반으로 반영이 실패한다
        assertThatThrownBy(() -> jobResultService.complete(job, writer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_jobs_article_type_active");

        // then: 앞 단계(글 갱신, article_contents)도 남지 않고 EXTRACT는 PROCESSING 그대로
        Map<String, Object> row = jdbcClient.sql(
                "SELECT title, extract_status, summary_status, fallback_type FROM articles WHERE id = :id")
                .param("id", articleId).query().singleRow();
        assertThat(row.get("title")).isNull();
        // 가져갈 때 이미 PROCESSING으로 바뀐 상태 그대로여야 한다(COMPLETED/PENDING으로 바뀌지 않음)
        assertThat(row.get("extract_status")).isEqualTo("PROCESSING");
        assertThat(row.get("summary_status")).isEqualTo("WAITING");
        assertThat(row.get("fallback_type")).isEqualTo("NONE");
        assertThat(contentCount(articleId)).isEqualTo(0);
        assertThat(summarizeJobCount(articleId)).isEqualTo(1); // 미리 넣어 둔 것뿐
        assertThat(jobStatus(jobId)).isEqualTo("PROCESSING");
    }

    @Test
    void 번호표가_바뀐_늦은_결과와_삭제된_글의_결과는_본문도_요약_작업도_만들지_않는다() throws Exception {
        // given: 처리기가 결과를 만들어 둔 뒤, 하나는 번호표가 바뀌고 하나는 글이 삭제된다
        when(safeHttpClient.fetch(anyString())).thenReturn(new FetchResult("https://example.com/final",
                "<html><body><p>본문</p></body></html>".getBytes(StandardCharsets.UTF_8), null));
        long staleArticle = insertArticle();
        long staleJob = insertJob(staleArticle);
        ClaimedJob stale = jobClaimService.claim(JobType.EXTRACT, "w1").orElseThrow();
        ResultWriter staleWriter = handler.handle(stale);
        jdbcClient.sql("UPDATE jobs SET lock_token = :t WHERE id = :id")
                .param("t", UUID.randomUUID()).param("id", staleJob).update();

        long deletedArticle = insertArticle();
        insertJob(deletedArticle);
        ClaimedJob deleted = jobClaimService.claim(JobType.EXTRACT, "w1").orElseThrow();
        ResultWriter deletedWriter = handler.handle(deleted);
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", deletedArticle).update();

        // when, then
        assertThat(jobResultService.complete(stale, staleWriter)).isEqualTo(CompletionOutcome.STALE);
        assertThat(jobResultService.complete(deleted, deletedWriter)).isEqualTo(CompletionOutcome.CANCELLED_DELETED);
        assertThat(contentCount(staleArticle) + contentCount(deletedArticle)).isEqualTo(0);
        assertThat(summarizeJobCount(staleArticle) + summarizeJobCount(deletedArticle)).isEqualTo(0);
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

        // when: 워커로 돌리면 오류 유형과 Retry-After가 실패 처리까지 전달된다
        Instant failedAt = testClock.instant();
        worker.runOnce(JobType.EXTRACT);

        // then: 기본 간격(1분)보다 긴 Retry-After 120초가 다음 시도 시각에 반영된다
        assertThat(jdbcClient.sql("SELECT error_type FROM jobs WHERE id = :id").param("id", jobId)
                .query(String.class).single()).isEqualTo("HTTP_429");
        assertThat(jdbcClient.sql("SELECT next_retry_at FROM jobs WHERE id = :id").param("id", jobId)
                .query(Timestamp.class).single().toInstant()).isEqualTo(failedAt.plusSeconds(120));
        assertThat(jdbcClient.sql("SELECT extract_status FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single()).isEqualTo("PENDING");
    }

    @Test
    void 정제_후_본문이_비면_EMPTY_CONTENT는_재시도_없이_작업과_글이_실패로_끝난다() throws Exception {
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
        assertThat(jobStatus(jobId)).isEqualTo("FAILED");
        assertThat(jdbcClient.sql("SELECT extract_status FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single()).isEqualTo("FAILED");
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

    private String fallbackType(long articleId) {
        return jdbcClient.sql("SELECT fallback_type FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single();
    }

    private Map<String, Object> contentRow(long articleId) {
        return jdbcClient.sql("SELECT content_html, content_truncated, fallback_summary FROM article_contents "
                + "WHERE article_id = :id").param("id", articleId).query().singleRow();
    }

    private int contentCount(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM article_contents WHERE article_id = :id")
                .param("id", articleId).query(Integer.class).single();
    }

    private int summarizeJobCount(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'SUMMARIZE'")
                .param("id", articleId).query(Integer.class).single();
    }

    private String jobStatus(long jobId) {
        return jdbcClient.sql("SELECT status FROM jobs WHERE id = :id").param("id", jobId).query(String.class).single();
    }
}
