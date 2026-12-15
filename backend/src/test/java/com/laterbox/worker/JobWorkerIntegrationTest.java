package com.laterbox.worker;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobFailedException;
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
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 작업 워커 실행 루프(PRD 4.3 트랜잭션 범위, Task 041). 테스트용 처리기로 성공·예상한 실패·예상 못한 예외를 조절한다.
 * 막는 사고: 처리 중에 DB 트랜잭션이 열려 있는 것, 실패한 작업이 멈추거나 바로 다시 도는 것, 처리기 없는 작업을 점유하는 것.
 */
class JobWorkerIntegrationTest extends IntegrationTestSupport {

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

    private ControllableHandler handler;
    private JobWorker worker;

    @BeforeEach
    void setUp() {
        // 다른 테스트가 남긴 대기·실행 중 작업이 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status IN ('PENDING', 'PROCESSING')").update();

        // 수집 처리기 하나만 둔 워커를 만든다. 요약 처리기는 없다
        handler = new ControllableHandler(jdbcClient);
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerSingleton("testExtractHandler", handler);
        worker = new JobWorker(jobClaimService, jobResultService, jobFailureService, leaseRecoveryService,
                beanFactory.getBeanProvider(JobHandler.class), testClock);
    }

    @Test
    void 대기_작업은_실행_중을_거쳐_완료되고_처리_중에는_트랜잭션이_없으며_결과는_반영_때_쓴다() {
        long articleId = insertArticle();
        long jobId = insertJob(articleId, "EXTRACT");

        assertThat(worker.runOnce(JobType.EXTRACT)).isTrue();

        // then: 처리기가 본 작업은 실행 중이었고 트랜잭션 밖이었다
        assertThat(handler.statusSeen).containsExactly("PROCESSING");
        assertThat(handler.transactionActiveSeen).containsExactly(false);
        // then: 작업은 완료, 결과는 글에 저장됐다
        assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
        assertThat(jdbcClient.sql("SELECT title FROM articles WHERE id = :id").param("id", articleId)
                .query(String.class).single()).isEqualTo("수집한 제목");
        assertThat(worker.runOnce(JobType.EXTRACT)).isFalse();
    }

    @Test
    void 예상한_실패는_재시도로_돌리고_예상_못한_예외는_실행_중으로_남겨_만료_복구에_맡긴다() {
        // when: 예상한 실패
        long failedJob = insertJob(insertArticle(), "EXTRACT");
        handler.failWith = "NETWORK_ERROR";
        worker.runOnce(JobType.EXTRACT);

        // then: 대기 + 1분 뒤 재시도
        assertThat(jobStatus(failedJob)).isEqualTo("PENDING");
        assertThat(jdbcClient.sql("SELECT error_type FROM jobs WHERE id = :id").param("id", failedJob)
                .query(String.class).single()).isEqualTo("NETWORK_ERROR");

        // when: 예상 못한 예외
        long brokenJob = insertJob(insertArticle(), "EXTRACT");
        handler.failWith = null;
        handler.throwUnexpected = true;
        worker.runOnce(JobType.EXTRACT);

        // then: 실행 중으로 남고, 점유 시간이 지나면 복구 루프가 대기로 돌린다
        assertThat(jobStatus(brokenJob)).isEqualTo("PROCESSING");
        testClock.advance(Duration.ofMinutes(3));
        worker.recoverExpired();
        assertThat(jobStatus(brokenJob)).isEqualTo("PENDING");
    }

    @Test
    void 처리기가_없는_종류는_가져가지_않고_일감이_있는_동안은_이어서_처리한다() {
        long summaryJob = insertJob(insertCompletedArticle(), "SUMMARIZE");
        long first = insertJob(insertArticle(), "EXTRACT");
        long second = insertJob(insertArticle(), "EXTRACT");

        worker.runSummarize();
        worker.runExtract();

        assertThat(jobStatus(summaryJob)).isEqualTo("PENDING");
        assertThat(jobStatus(first)).isEqualTo("COMPLETED");
        assertThat(jobStatus(second)).isEqualTo("COMPLETED");
    }

    /** 성공·예상한 실패·예상 못한 예외를 고를 수 있는 테스트용 수집 처리기. */
    static class ControllableHandler implements JobHandler {

        private final JdbcClient jdbcClient;
        final List<String> statusSeen = new ArrayList<>();             // 처리 중에 본 작업 상태
        final List<Boolean> transactionActiveSeen = new ArrayList<>(); // 처리 중에 트랜잭션이 열려 있었는지
        String failWith;          // 값이 있으면 이 오류 유형으로 실패한다
        boolean throwUnexpected;  // true면 예상 못한 예외를 던진다

        ControllableHandler(JdbcClient jdbcClient) {
            this.jdbcClient = jdbcClient;
        }

        @Override
        public JobType jobType() {
            return JobType.EXTRACT;
        }

        @Override
        public ResultWriter handle(ClaimedJob job) {
            // 1. 처리 중의 상태를 기록한다
            statusSeen.add(jdbcClient.sql("SELECT status FROM jobs WHERE id = :id").param("id", job.id())
                    .query(String.class).single());
            transactionActiveSeen.add(TransactionSynchronizationManager.isActualTransactionActive());

            // 2. 고른 결과를 낸다
            if (failWith != null) {
                throw new JobFailedException(failWith, "테스트 실패");
            }
            if (throwUnexpected) {
                throw new IllegalStateException("테스트용 예상 못한 예외");
            }
            return new ResultWriter() {
                @Override
                public void write(Long articleId) {
                    jdbcClient.sql("""
                                    UPDATE articles SET title = '수집한 제목', extract_status = 'COMPLETED',
                                                        summary_status = 'PENDING'
                                     WHERE id = :id
                                    """)
                            .param("id", articleId).update();
                }
            };
        }
    }

    private long insertArticle() {
        return insertArticle("PENDING", "WAITING");
    }

    private long insertCompletedArticle() {
        return insertArticle("COMPLETED", "PENDING");
    }

    private long insertArticle(String extractStatus, String summaryStatus) {
        String username = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Long userId = userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now())).getId();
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

    private long insertJob(long articleId, String jobType) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, 'PENDING', 'AUTO', 0, :now, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType)
                .param("now", Timestamp.from(testClock.instant()))
                .query(Long.class).single();
    }

    private String jobStatus(long jobId) {
        return jdbcClient.sql("SELECT status FROM jobs WHERE id = :id").param("id", jobId).query(String.class).single();
    }
}
