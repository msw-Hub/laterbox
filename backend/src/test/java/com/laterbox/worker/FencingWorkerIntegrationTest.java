package com.laterbox.worker;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailureService;
import com.laterbox.job.service.JobHandler;
import com.laterbox.job.service.JobResultService;
import com.laterbox.job.service.LeaseRecoveryService;
import com.laterbox.job.service.ResultWriter;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 2단계 완료 기준의 fencing 증명(PRD 10장 2단계, Task 042). 이전 실행이 살아 있는 상태에서 점유 시간이 끝나고
 * 새 실행이 가져가 완료한 뒤, 이전 실행이 늦게 끝나도 그 결과는 0건 반영된다. 워커 두 개를 실제로 동시에 돌린다.
 */
class FencingWorkerIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobResultService jobResultService;

    @Autowired
    JobFailureService jobFailureService;

    @Autowired
    LeaseRecoveryService leaseRecoveryService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @BeforeEach
    void clearActiveJobs() {
        // 다른 테스트가 남긴 대기·실행 중 작업이 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status IN ('PENDING', 'PROCESSING')").update();
    }

    @Test
    void 이전_실행이_살아_있는_동안_만료되고_새_실행이_끝나면_이전_실행의_결과는_0건_반영된다() throws Exception {
        // given: 처리 중에 멈춰 서는 이전 워커와, 바로 끝내는 새 워커
        long articleId = insertArticle();
        long jobId = insertJob(articleId);
        CountDownLatch oldStarted = new CountDownLatch(1);  // 이전 워커가 처리에 들어갔는지
        CountDownLatch releaseOld = new CountDownLatch(1);  // 이전 워커를 놓아줄 신호
        JobWorker oldWorker = workerWith(new TitleHandler("old-result", oldStarted, releaseOld));
        JobWorker newWorker = workerWith(new TitleHandler("new-result", null, null));

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            // when: 1. 이전 워커가 가져가 처리 중에 멈춘다
            Future<Boolean> oldRun = executor.submit(() -> oldWorker.runOnce(JobType.EXTRACT));
            assertThat(oldStarted.await(10, TimeUnit.SECONDS)).isTrue();
            int oldAttempt = attemptCount(jobId);

            // when: 2. 점유 시간(2분)이 지나 복구되고, 재시도 시각(1분)이 지나 새 워커가 가져가 끝낸다
            testClock.advance(Duration.ofMinutes(3));
            leaseRecoveryService.recoverExpired();
            testClock.advance(Duration.ofMinutes(2));
            assertThat(newWorker.runOnce(JobType.EXTRACT)).isTrue();
            assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");

            // when: 3. 이전 워커가 늦게 끝나 결과를 반영하려 한다
            releaseOld.countDown();
            assertThat(oldRun.get(10, TimeUnit.SECONDS)).isTrue();

            // then: 새 실행의 결과만 남고 작업은 완료 그대로, 시도는 이전 1회 + 새 1회
            assertThat(title(articleId)).isEqualTo("new-result");
            assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
            assertThat(oldAttempt).isEqualTo(1);
            assertThat(attemptCount(jobId)).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    // 처리기 하나만 둔 워커
    private JobWorker workerWith(JobHandler handler) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("handler", handler);
        return new JobWorker(jobClaimService, jobResultService, jobFailureService, leaseRecoveryService,
                beanFactory.getBeanProvider(JobHandler.class), testClock);
    }

    /** 글 제목에 자기 이름을 남기는 처리기. 신호를 주면 처리 중에 멈춰 선다. */
    class TitleHandler implements JobHandler {

        private final String title;
        private final CountDownLatch started; // 처리에 들어가면 내린다. 없으면 null
        private final CountDownLatch release; // 이 신호까지 기다린다. 없으면 바로 끝낸다

        TitleHandler(String title, CountDownLatch started, CountDownLatch release) {
            this.title = title;
            this.started = started;
            this.release = release;
        }

        @Override
        public JobType jobType() {
            return JobType.EXTRACT;
        }

        @Override
        public ResultWriter handle(ClaimedJob job) {
            // 1. 멈춰 서야 하면 신호를 기다린다
            if (started != null) {
                started.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            // 2. 결과로 제목을 남긴다
            return new ResultWriter() {
                @Override
                public void write(Long articleId) {
                    jdbcClient.sql("UPDATE articles SET title = :title WHERE id = :id")
                            .param("title", title).param("id", articleId).update();
                }
            };
        }
    }

    private long insertArticle() {
        String username = "n" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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

    private int attemptCount(long jobId) {
        return jdbcClient.sql("SELECT attempt_count FROM jobs WHERE id = :id").param("id", jobId)
                .query(Integer.class).single();
    }

    private String title(long articleId) {
        return jdbcClient.sql("SELECT title FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single();
    }
}
