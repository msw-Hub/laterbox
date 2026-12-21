package com.laterbox.job;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobClaimRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.CircuitBreakerService;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 작업 가져오기(PRD 4.3, Task 037, DEVLOG Task 032 확정 시나리오). 막는 사고:
 * 두 워커가 같은 작업을 실행하는 것, 삭제된 글이나 이용 중지된 회원의 작업을 실행하는 것,
 * 중지된 회원의 작업이 앞을 막아 다른 사용자의 작업이 멈추는 것, 작업과 글 상태가 어긋나는 것.
 */
class JobClaimIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobClaimRepository jobClaimRepository;

    @Autowired
    CircuitBreakerService circuitBreakerService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @Autowired
    PlatformTransactionManager transactionManager;

    @BeforeEach
    void clearPendingJobs() {
        // 다른 테스트가 남긴 대기 작업이 가져오기 후보에 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status = 'PENDING'").update();
    }

    @Test
    void 워커_2개가_동시에_가져가도_한_작업은_한_워커만_가져가고_글은_수집_중이_된다() throws Exception {
        // given: 대기 작업 하나
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", "AUTO", Duration.ZERO);

        // when: 워커 2개가 동시에 가져간다
        List<Optional<ClaimedJob>> results = claimConcurrently(2, JobType.EXTRACT);

        // then: 하나만 가져가고, 작업은 실행 중(시도 1회, 번호표, 2분 점유), 글은 4.2 표의 수집 중 행
        List<ClaimedJob> claimedJobs = new ArrayList<>();
        for (Optional<ClaimedJob> result : results) {
            if (result.isPresent()) {
                claimedJobs.add(result.get());
            }
        }
        assertThat(claimedJobs).hasSize(1);
        ClaimedJob claimed = claimedJobs.get(0);
        assertThat(claimed.id()).isEqualTo(jobId);
        Map<String, Object> job = job(jobId);
        assertThat(job.get("status")).isEqualTo("PROCESSING");
        assertThat(job.get("attempt_count")).isEqualTo(1);
        assertThat(job.get("lock_token")).isEqualTo(claimed.lockToken());
        assertThat(((Timestamp) job.get("lease_until")).toInstant())
                .isEqualTo(testClock.instant().plus(Duration.ofMinutes(2)));
        assertThat(articleStatus(articleId)).isEqualTo("PROCESSING/WAITING");

        // when, then: 이미 실행 중이면 다시 가져가지 않는다
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-3")).isEmpty();
    }

    @Test
    void 다시_가져갈_때마다_시도_횟수가_오르고_새_번호표가_나온다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", "AUTO", Duration.ZERO);
        UUID first = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow().lockToken();

        // given: 실패해 대기로 돌아갔다(실패 처리는 Task 039. 여기서는 상태만 되돌린다)
        jdbcClient.sql("UPDATE jobs SET status = 'PENDING', worker_id = NULL, lock_token = NULL, lease_until = NULL WHERE id = :id")
                .param("id", jobId).update();

        ClaimedJob second = jobClaimService.claim(JobType.EXTRACT, "worker-2").orElseThrow();
        assertThat(second.attemptCount()).isEqualTo(2);
        assertThat(second.lockToken()).isNotEqualTo(first);
    }

    @Test
    void 요약_작업은_30분_점유하고_글은_요약_중이_되며_재시도_시각_전이면_가져가지_않는다() {
        long ready = insertArticle(newMember(), "COMPLETED", "PENDING");
        long later = insertArticle(newMember(), "COMPLETED", "PENDING");
        long readyJob = insertJob(ready, "SUMMARIZE", "AUTO", Duration.ZERO);
        insertJob(later, "SUMMARIZE", "AUTO", Duration.ofMinutes(-10)); // 10분 뒤에 재시도

        ClaimedJob claimed = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();

        assertThat(claimed.id()).isEqualTo(readyJob);
        assertThat(claimed.leaseUntil()).isEqualTo(testClock.instant().plus(Duration.ofMinutes(30)));
        assertThat(articleStatus(ready)).isEqualTo("COMPLETED/PROCESSING");
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-2")).isEmpty();
        // 수집 작업 가져오기는 요약 작업을 건드리지 않는다
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-3")).isEmpty();
    }

    @Test
    void 삭제된_글의_대기_작업은_가져가지_않고_취소한다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", "AUTO", Duration.ZERO);
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();

        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isEmpty();
        assertThat(job(jobId).get("status")).isEqualTo("CANCELLED");
        assertThat(job(jobId).get("error_type")).isEqualTo("CANCELLED_BY_DELETE");
        assertThat(job(jobId).get("attempt_count")).isEqualTo(0);
    }

    @Test
    void 이용_중지된_회원의_작업은_수동_실행도_그대로_두고_다른_사용자를_처리하며_다시_허용하면_가져간다() {
        // given: 중지된 회원의 수집·요약(수동) 작업이 앞에 있고, 다른 회원의 작업이 뒤에 있다
        Long suspended = newMember();
        long extract = insertJob(insertArticle(suspended, "PENDING", "WAITING"), "EXTRACT", "AUTO", Duration.ofMinutes(5));
        long manual = insertJob(insertArticle(suspended, "COMPLETED", "PENDING"), "SUMMARIZE", "MANUAL", Duration.ofMinutes(5));
        long other = insertJob(insertArticle(newMember(), "PENDING", "WAITING"), "EXTRACT", "AUTO", Duration.ZERO);
        setUserStatus(suspended, "SUSPENDED");

        // when, then: 다른 회원의 작업을 가져가고, 중지된 회원의 작업은 대기 그대로·시도 0회
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow().id()).isEqualTo(other);
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isEmpty();
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
        for (long jobId : new long[]{extract, manual}) {
            assertThat(job(jobId).get("status")).isEqualTo("PENDING");
            assertThat(job(jobId).get("attempt_count")).isEqualTo(0);
        }

        // when, then: 다시 허용하면 다음 가져오기부터 처리한다
        setUserStatus(suspended, "APPROVED");
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow().id()).isEqualTo(extract);
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow().id()).isEqualTo(manual);
    }

    @Test
    void 실행_중에_이용이_중지돼도_작업과_번호표는_그대로다() {
        // 중지 조건은 가져올 때만 본다. 번호표가 그대로여야 결과 반영(Task 038)이 통과한다
        Long member = newMember();
        long jobId = insertJob(insertArticle(member, "PENDING", "WAITING"), "EXTRACT", "AUTO", Duration.ZERO);
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();

        setUserStatus(member, "SUSPENDED");

        assertThat(job(jobId).get("status")).isEqualTo("PROCESSING");
        assertThat(job(jobId).get("lock_token")).isEqualTo(claimed.lockToken());
    }

    @Test
    void 글을_먼저_잠근_삭제와_겹치면_가져오기는_기다리지_않고_건너뛰고_삭제가_대기_작업을_취소한다() throws Exception {
        // given: 대기 작업 하나. 다른 트랜잭션이 삭제처럼 글 → 작업 순서로 잠근다
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", "AUTO", Duration.ZERO);
        CountDownLatch articleLocked = new CountDownLatch(1);
        CountDownLatch claimDone = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> deletion = executor.submit(() -> {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    // 1. 글을 지워 글 행을 잠근다(ArticleDeleteService의 1단계와 같은 순서)
                    jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();
                    articleLocked.countDown();
                    try {
                        claimDone.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    // 2. 그다음 대기 작업을 취소한다(2단계)
                    jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE' "
                            + "WHERE article_id = :id AND status = 'PENDING'").param("id", articleId).update();
                });
            });
            articleLocked.await(30, TimeUnit.SECONDS);

            // when: 글이 잠긴 동안 가져간다. 작업만 잠갔다면 글 상태를 바꾸다 삭제와 서로 기다린다
            Optional<ClaimedJob> claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1");
            claimDone.countDown();
            deletion.get(30, TimeUnit.SECONDS);

            // then: 가져오기는 건너뛰었고, 삭제는 끝까지 반영됐다
            assertThat(claimed).isEmpty();
            assertThat(job(jobId).get("status")).isEqualTo("CANCELLED");
            assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isEmpty();
        } finally {
            claimDone.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void 일괄_처리_시간대_밖에서는_요약은_수동_실행만_가져가고_본문_수집은_제한이_없다() {
        // given: 오래 기다린 자동 요약, 그 뒤의 수동 요약, 수집 작업
        long auto = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING"), "SUMMARIZE", "AUTO", Duration.ofMinutes(5));
        long manual = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING"), "SUMMARIZE", "MANUAL", Duration.ZERO);
        long extract = insertJob(insertArticle(newMember(), "PENDING", "WAITING"), "EXTRACT", "AUTO", Duration.ZERO);
        // 컨텍스트의 시간대는 하루 전체라, 정오(01:00~07:00 밖)에 멈춘 시계로 서비스를 직접 만든다
        JobClaimService outsideWindow = new JobClaimService(jobClaimRepository,
                new BatchWindow(LocalTime.of(1, 0), LocalTime.of(7, 0)), circuitBreakerService,
                Clock.fixed(Instant.parse("2100-01-01T03:00:00Z"), ZoneOffset.UTC));

        // when, then
        assertThat(outsideWindow.claim(JobType.SUMMARIZE, "worker-1").orElseThrow().id()).isEqualTo(manual);
        assertThat(outsideWindow.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
        assertThat(job(auto).get("status")).isEqualTo("PENDING");
        assertThat(job(auto).get("attempt_count")).isEqualTo(0);
        assertThat(outsideWindow.claim(JobType.EXTRACT, "worker-1").orElseThrow().id()).isEqualTo(extract);
    }

    // 워커 count개가 CountDownLatch로 한꺼번에 가져간다
    private List<Optional<ClaimedJob>> claimConcurrently(int count, JobType jobType) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count); // 모든 워커가 출발선에 섰는지
        CountDownLatch start = new CountDownLatch(1);
        try {
            // 1. 모든 워커가 출발선에 서서 출발 신호를 기다리게 한다
            List<Future<Optional<ClaimedJob>>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String workerId = "worker-" + i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return jobClaimService.claim(jobType, workerId);
                }));
            }
            // 2. 모두 선 뒤에 동시에 출발시키고 결과를 모은다
            ready.await(30, TimeUnit.SECONDS);
            start.countDown();
            List<Optional<ClaimedJob>> results = new ArrayList<>();
            for (Future<Optional<ClaimedJob>> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private Long newMember() {
        String username = "j" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now())).getId();
    }

    private void setUserStatus(Long userId, String status) {
        jdbcClient.sql("UPDATE users SET status = :status WHERE id = :id")
                .param("status", status).param("id", userId).update();
    }

    private long insertArticle(Long userId, String extractStatus, String summaryStatus) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :extract, :summary, 'NONE', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("extract", extractStatus).param("summary", summaryStatus)
                .query(Long.class).single();
    }

    // 재시도 시각을 지금보다 waited만큼 앞에 둔다(음수면 아직 때가 안 됨). 오래 기다린 작업이 먼저 나간다
    private long insertJob(long articleId, String jobType, String runMode, Duration waited) {
        Timestamp nextRetryAt = Timestamp.from(testClock.instant().minus(waited));
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, 'PENDING', :runMode, 0, :nextRetryAt, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType).param("runMode", runMode)
                .param("nextRetryAt", nextRetryAt)
                .query(Long.class).single();
    }

    private Map<String, Object> job(long jobId) {
        return jdbcClient.sql("SELECT status, attempt_count, lock_token, lease_until, error_type FROM jobs WHERE id = :id")
                .param("id", jobId).query().singleRow();
    }

    private String articleStatus(long articleId) {
        return jdbcClient.sql("SELECT extract_status || '/' || summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }
}
