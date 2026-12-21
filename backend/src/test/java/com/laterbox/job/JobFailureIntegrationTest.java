package com.laterbox.job;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobFailureRepository;
import com.laterbox.job.domain.repository.JobResultRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.FailureOutcome;
import com.laterbox.job.service.CircuitBreakerService;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailureService;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실패 처리와 재시도 예약(PRD 4.3, 4.4, Task 039, DEVLOG Task 032 확정 시나리오 D·E5·E6). 막는 사고:
 * 실패한 작업이 바로 다시 돌거나 끝없이 재시도되는 것, 작업과 글 상태가 어긋나는 것,
 * 삭제한 글을 다시 시도하는 것, 늦은 실패 보고가 새 실행을 덮어쓰는 것.
 */
class JobFailureIntegrationTest extends IntegrationTestSupport {

    private static final String ERROR = "NETWORK_ERROR";

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobFailureService jobFailureService;

    @Autowired
    JobResultRepository jobResultRepository;

    @Autowired
    JobFailureRepository jobFailureRepository;

    @Autowired
    CircuitBreakerService circuitBreakerService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @BeforeEach
    void clearPendingJobs() {
        // 다른 테스트가 남긴 대기 작업이 가져오기 후보에 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status = 'PENDING'").update();
    }

    @Test
    void 수집_실패는_1분_10분_1시간_뒤에_다시_시도하고_4번째_실패면_최종_실패다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        Duration[] delays = {Duration.ofMinutes(1), Duration.ofMinutes(10), Duration.ofHours(1)};

        for (int attempt = 1; attempt <= 3; attempt++) {
            // when: 가져가서 실패한다
            ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
            Instant failedAt = testClock.instant();
            assertThat(jobFailureService.fail(claimed, ERROR, "연결 실패")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);

            // then: 대기로 돌아가 재시도 시각이 정해지고, 점유 정보는 비며, 글은 수집 대기 행이다
            Map<String, Object> job = job(jobId);
            assertThat(job.get("status")).isEqualTo("PENDING");
            assertThat(job.get("attempt_count")).isEqualTo(attempt);
            assertThat(((Timestamp) job.get("next_retry_at")).toInstant()).isEqualTo(failedAt.plus(delays[attempt - 1]));
            assertThat(job.get("lock_token")).isNull();
            assertThat(job.get("error_type")).isEqualTo(ERROR);
            assertThat(articleStatus(articleId)).isEqualTo("PENDING/WAITING");

            // then: 재시도 시각 전에는 가져가지 않고, 지나면 가져간다
            testClock.advance(delays[attempt - 1].minusSeconds(1));
            assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isEmpty();
            testClock.advance(Duration.ofSeconds(1));
        }

        // when: 4번째 시도도 실패한다
        ClaimedJob last = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        assertThat(last.attemptCount()).isEqualTo(4);
        assertThat(jobFailureService.fail(last, ERROR, "연결 실패")).isEqualTo(FailureOutcome.FAILED);

        // then: 최종 실패, 글은 수집 실패·요약 불가 행
        assertThat(job(jobId).get("status")).isEqualTo("FAILED");
        assertThat(articleStatus(articleId)).isEqualTo("FAILED/NOT_AVAILABLE");
        assertThat(jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'SUMMARIZE'")
                .param("id", articleId).query(Integer.class).single()).isEqualTo(0); // 최종 실패면 요약 작업을 만들지 않는다
    }

    @Test
    void 요약_실패는_요약_대기로_돌아가고_최종_실패면_대체_요약은_그대로_요약만_실패다() {
        long retried = insertArticle(newMember(), "COMPLETED", "PENDING", "EXCERPT");
        insertJob(retried, "SUMMARIZE", 0);
        ClaimedJob first = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        assertThat(jobFailureService.fail(first, "MODEL_ERROR", "모델 오류")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);
        assertThat(articleStatus(retried)).isEqualTo("COMPLETED/PENDING");

        // given: 이미 3번 시도한 요약 작업
        long finalOne = insertArticle(newMember(), "COMPLETED", "PENDING", "EXCERPT");
        long jobId = insertJob(finalOne, "SUMMARIZE", 3);
        ClaimedJob last = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();

        assertThat(jobFailureService.fail(last, "MODEL_ERROR", "모델 오류")).isEqualTo(FailureOutcome.FAILED);
        assertThat(job(jobId).get("status")).isEqualTo("FAILED");
        assertThat(articleStatus(finalOne)).isEqualTo("COMPLETED/FAILED");
        assertThat(jdbcClient.sql("SELECT fallback_type FROM articles WHERE id = :id").param("id", finalOne)
                .query(String.class).single()).isEqualTo("EXCERPT");
    }

    @Test
    void 실행_도중_글이_삭제되면_재시도하지_않고_취소한다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();

        assertThat(jobFailureService.fail(claimed, ERROR, "연결 실패")).isEqualTo(FailureOutcome.CANCELLED_DELETED);
        assertThat(job(jobId).get("status")).isEqualTo("CANCELLED");
        assertThat(job(jobId).get("error_type")).isEqualTo("CANCELLED_BY_DELETE");
    }

    @Test
    void 번호표가_다른_늦은_실패_보고는_아무것도_바꾸지_않는다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        ClaimedJob old = new ClaimedJob(claimed.id(), claimed.articleId(), claimed.jobType(), UUID.randomUUID(),
                claimed.attemptCount(), claimed.leaseUntil(), claimed.runMode());

        assertThat(jobFailureService.fail(old, ERROR, "연결 실패")).isEqualTo(FailureOutcome.STALE);
        assertThat(job(jobId).get("status")).isEqualTo("PROCESSING");
        assertThat(job(jobId).get("lock_token")).isEqualTo(claimed.lockToken());
        assertThat(articleStatus(articleId)).isEqualTo("PROCESSING/WAITING");
    }

    @Test
    void 요약_도중_이용이_중지된_뒤_실패하면_시도_1회로_세고_다시_허용될_때까지_가져가지_않으며_4번째면_최종_실패다() {
        // given: 요약을 가져간 뒤 이용이 중지됐다
        Long member = newMember();
        long articleId = insertArticle(member, "COMPLETED", "PENDING", "NONE");
        long jobId = insertJob(articleId, "SUMMARIZE", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        setUserStatus(member, "SUSPENDED");

        // when: AI 오류로 실패한다
        assertThat(jobFailureService.fail(claimed, "MODEL_TIMEOUT", "20분 제한")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);

        // then: 시도 1회로 세고 대기로 돌아가지만, 재시도 시각이 지나도 다시 허용될 때까지 가져가지 않는다
        assertThat(job(jobId).get("attempt_count")).isEqualTo(1);
        testClock.advance(Duration.ofMinutes(11)); // 재시도 시각(1분)과 타임아웃 회로 차단(10분)이 모두 지난 뒤
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
        setUserStatus(member, "APPROVED");
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow().id()).isEqualTo(jobId);

        // when, then: 4번째 시도 도중 다시 중지돼도 실패하면 최종 실패다
        jdbcClient.sql("UPDATE jobs SET status = 'PENDING', worker_id = NULL, lock_token = NULL, lease_until = NULL, attempt_count = 3 WHERE id = :id")
                .param("id", jobId).update();
        ClaimedJob fourth = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        setUserStatus(member, "SUSPENDED");
        assertThat(jobFailureService.fail(fourth, "MODEL_TIMEOUT", "20분 제한")).isEqualTo(FailureOutcome.FAILED);
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/FAILED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVALID_URL", "SSRF_BLOCKED", "UNSUPPORTED_CONTENT_TYPE", "RESPONSE_TOO_LARGE",
            "HTTP_4XX", "PARSE_FAILED", "EMPTY_CONTENT"})
    void 즉시_실패_유형은_1회째_실패에서_최종_실패다(String errorType) {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();

        assertThat(jobFailureService.fail(claimed, errorType, "영구 오류")).isEqualTo(FailureOutcome.FAILED);

        assertThat(job(jobId).get("status")).isEqualTo("FAILED");
        assertThat(job(jobId).get("error_type")).isEqualTo(errorType);
        assertThat(articleStatus(articleId)).isEqualTo("FAILED/NOT_AVAILABLE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"HTTP_429", "HTTP_5XX", "HTTP_408", "NETWORK_ERROR"})
    void 재시도_유형은_1회째_실패에서_대기로_돌아가고_재시도_시각이_정해진다(String errorType) {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        Instant failedAt = testClock.instant();

        assertThat(jobFailureService.fail(claimed, errorType, "일시 오류")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);

        assertThat(job(jobId).get("status")).isEqualTo("PENDING");
        assertThat(((Timestamp) job(jobId).get("next_retry_at")).toInstant()).isEqualTo(failedAt.plus(Duration.ofMinutes(1)));
        assertThat(articleStatus(articleId)).isEqualTo("PENDING/WAITING");
    }

    @Test
    void HTTP_429의_Retry_After_600초는_10분_뒤에_다시_시도한다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        Instant failedAt = testClock.instant();

        assertThat(jobFailureService.fail(claimed, "HTTP_429", "요청 제한", "600")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);

        assertThat(((Timestamp) job(jobId).get("next_retry_at")).toInstant()).isEqualTo(failedAt.plus(Duration.ofMinutes(10)));
    }

    @Test
    void 모르는_오류_유형은_DB에_빈_값으로_저장하고_원래_이름은_마지막_오류에_남기며_재시도한다() {
        // given: PRD 4.6 표에 없는 이름(오타). jobs.error_type의 CHECK 제약은 15종만 허용한다
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();

        // when
        FailureOutcome outcome = jobFailureService.fail(claimed, "HTTP_5XXX", "일시 오류");

        // then: 제약 위반으로 되돌아가지 않고 기본 4회 규칙대로 재시도가 예약된다
        assertThat(outcome).isEqualTo(FailureOutcome.RETRY_SCHEDULED);
        assertThat(job(jobId).get("status")).isEqualTo("PENDING");
        assertThat(job(jobId).get("error_type")).isNull();
        assertThat(job(jobId).get("last_error")).isEqualTo("[HTTP_5XXX] 일시 오류");
    }

    @Test
    void 처리기가_삭제_취소를_알리면_글이_삭제되지_않았어도_취소하고_글은_그대로다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING", "NONE");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();

        assertThat(jobFailureService.fail(claimed, "CANCELLED_BY_DELETE", "삭제됨")).isEqualTo(FailureOutcome.CANCELLED_DELETED);

        assertThat(job(jobId).get("status")).isEqualTo("CANCELLED");
        assertThat(job(jobId).get("error_type")).isEqualTo("CANCELLED_BY_DELETE");
        assertThat(articleStatus(articleId)).isEqualTo("PROCESSING/WAITING"); // 글 상태는 바꾸지 않는다
    }

    @Test
    void PRD_4_6_예시_MODEL_TIMEOUT_1회_뒤_MODEL_INVALID_OUTPUT이_나오면_2회째에_최종_실패다() {
        long articleId = insertArticle(newMember(), "COMPLETED", "PENDING", "EXCERPT");
        long jobId = insertJob(articleId, "SUMMARIZE", 0);

        // 1회째: MODEL_TIMEOUT은 4회까지 허용이라 재시도 예약
        ClaimedJob first = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        assertThat(jobFailureService.fail(first, "MODEL_TIMEOUT", "20분 제한")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);
        testClock.advance(Duration.ofMinutes(11)); // 타임아웃 회로 차단(10분)이 지난 뒤

        // 2회째: MODEL_INVALID_OUTPUT은 2회까지라 attempt 2 >= 2 이므로 바로 최종 실패
        ClaimedJob second = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        assertThat(second.attemptCount()).isEqualTo(2);
        assertThat(jobFailureService.fail(second, "MODEL_INVALID_OUTPUT", "형식 오류")).isEqualTo(FailureOutcome.FAILED);

        assertThat(job(jobId).get("status")).isEqualTo("FAILED");
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/FAILED");
    }

    @Test
    void MODEL_INVALID_OUTPUT_1회째_실패는_재시도한다() {
        long articleId = insertArticle(newMember(), "COMPLETED", "PENDING", "EXCERPT");
        insertJob(articleId, "SUMMARIZE", 0);
        ClaimedJob first = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();

        assertThat(jobFailureService.fail(first, "MODEL_INVALID_OUTPUT", "형식 오류")).isEqualTo(FailureOutcome.RETRY_SCHEDULED);
    }

    @Test
    void 자동_요약의_재시도는_다음_일괄_처리_시간대로_미루고_수동_실행은_미루지_않는다() {
        // given: 자동·수동 요약을 하나씩 가져갔다
        long autoJob = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING", "NONE"), "SUMMARIZE", 0);
        ClaimedJob auto = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        long manualJob = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING", "NONE"), "SUMMARIZE", 0);
        jdbcClient.sql("UPDATE jobs SET run_mode = 'MANUAL' WHERE id = :id").param("id", manualJob).update();
        ClaimedJob manual = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        // 한국 시각 정오(01:00~07:00 밖)에 실패한 것으로 본다
        JobFailureService outsideWindow = new JobFailureService(jobResultRepository, jobFailureRepository,
                new BatchWindow(LocalTime.of(1, 0), LocalTime.of(7, 0)), circuitBreakerService,
                Clock.fixed(Instant.parse("2100-01-01T03:00:00Z"), ZoneOffset.UTC));

        // when
        outsideWindow.fail(auto, "MODEL_ERROR", "모델 오류");
        outsideWindow.fail(manual, "MODEL_ERROR", "모델 오류");

        // then: 자동은 다음 날 01:00(한국 시각), 수동은 1분 뒤
        assertThat(((Timestamp) job(autoJob).get("next_retry_at")).toInstant())
                .isEqualTo(Instant.parse("2100-01-01T16:00:00Z"));
        assertThat(((Timestamp) job(manualJob).get("next_retry_at")).toInstant())
                .isEqualTo(Instant.parse("2100-01-01T03:01:00Z"));
    }

    private Long newMember() {
        String username = "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now())).getId();
    }

    private void setUserStatus(Long userId, String status) {
        jdbcClient.sql("UPDATE users SET status = :status WHERE id = :id")
                .param("status", status).param("id", userId).update();
    }

    private long insertArticle(Long userId, String extractStatus, String summaryStatus, String fallbackType) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :extract, :summary, :fallback, false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("extract", extractStatus)
                .param("summary", summaryStatus).param("fallback", fallbackType)
                .query(Long.class).single();
    }

    private long insertJob(long articleId, String jobType, int attemptCount) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, 'PENDING', 'AUTO', :attempt, :now, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType).param("attempt", attemptCount)
                .param("now", Timestamp.from(testClock.instant()))
                .query(Long.class).single();
    }

    private Map<String, Object> job(long jobId) {
        return jdbcClient.sql("""
                        SELECT status, attempt_count, next_retry_at, lock_token, error_type, last_error FROM jobs WHERE id = :id
                        """)
                .param("id", jobId).query().singleRow();
    }

    private String articleStatus(long articleId) {
        return jdbcClient.sql("SELECT extract_status || '/' || summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }
}
