package com.laterbox.job;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.JobFailureRepository;
import com.laterbox.job.domain.repository.LeaseRecoveryRepository;
import com.laterbox.job.domain.rule.BatchWindow;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.CompletionOutcome;
import com.laterbox.job.service.JobClaimService;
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
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * lease 만료 복구(PRD 4.3, 4.4, Task 040, DEVLOG Task 032 확정 시나리오 C·D·E7). 막는 사고:
 * 서버가 강제 종료돼 실행 중으로 남은 작업이 영영 멈추는 것, 강제 종료가 반복돼 끝없이 재시작하는 것,
 * 복구 뒤 예전 실행의 늦은 결과가 반영되는 것, 삭제된 글이나 중지된 회원의 작업을 다시 돌리는 것.
 */
class LeaseRecoveryIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobResultService jobResultService;

    @Autowired
    LeaseRecoveryService leaseRecoveryService;

    @Autowired
    LeaseRecoveryRepository leaseRecoveryRepository;

    @Autowired
    JobFailureRepository jobFailureRepository;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    private final List<Long> written = new ArrayList<>(); // 결과를 저장한 글 ID

    // 결과를 저장하는 대신 글 ID만 적어 두는 처리기
    private final ResultWriter writer = new ResultWriter() {
        @Override
        public void write(Long articleId) {
            written.add(articleId);
        }
    };

    @BeforeEach
    void clearActiveJobs() {
        // 다른 테스트가 남긴 대기·실행 중 작업이 가져오기와 복구 대상에 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status IN ('PENDING', 'PROCESSING')").update();
    }

    @Test
    void 만료된_작업은_대기로_돌아가고_예전_실행의_늦은_결과는_반영되지_않는다() {
        // given: 수집 작업을 가져간 채 서버가 꺼졌다
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", 0);
        ClaimedJob old = jobClaimService.claim(JobType.EXTRACT, "worker-old").orElseThrow();

        // when, then: 점유 시간(2분) 안에는 복구하지 않는다
        testClock.advance(Duration.ofMinutes(1));
        leaseRecoveryService.recoverExpired();
        assertThat(job(jobId).get("status")).isEqualTo("PROCESSING");

        // when: 점유 시간이 지난 뒤 다시 켜져 복구한다
        testClock.advance(Duration.ofMinutes(2));
        Instant recoveredAt = testClock.instant();
        leaseRecoveryService.recoverExpired();

        // then: 대기로 돌아가 1분 뒤 재시도, 점유 정보는 비고, 글은 수집 대기 행
        Map<String, Object> job = job(jobId);
        assertThat(job.get("status")).isEqualTo("PENDING");
        assertThat(((Timestamp) job.get("next_retry_at")).toInstant()).isEqualTo(recoveredAt.plus(Duration.ofMinutes(1)));
        assertThat(job.get("lock_token")).isNull();
        assertThat(articleStatus(articleId)).isEqualTo("PENDING/WAITING");

        // then: 예전 실행이 뒤늦게 끝나도 반영되지 않는다
        assertThat(jobResultService.complete(old, writer)).isEqualTo(CompletionOutcome.STALE);
        assertThat(written).isEmpty();
    }

    @Test
    void 강제_종료가_반복돼도_4번째_만료에서_최종_실패로_멈춘다() {
        long articleId = insertArticle(newMember(), "PENDING", "WAITING");
        long jobId = insertJob(articleId, "EXTRACT", 0);

        for (int attempt = 1; attempt <= 4; attempt++) {
            // 가져간 채 꺼지고, 점유 시간이 지나 복구된 뒤, 재시도 시각까지 기다린다
            assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isPresent();
            testClock.advance(Duration.ofMinutes(3));
            leaseRecoveryService.recoverExpired();
            testClock.advance(Duration.ofHours(2));
        }

        assertThat(job(jobId).get("status")).isEqualTo("FAILED");
        assertThat(job(jobId).get("attempt_count")).isEqualTo(4);
        assertThat(articleStatus(articleId)).isEqualTo("FAILED/NOT_AVAILABLE");
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1")).isEmpty();
    }

    @Test
    void 만료_사이에_글이_삭제됐으면_취소하고_요약의_최종_만료는_요약만_실패다() {
        // given: 수집 작업은 실행 중에 글이 삭제됐고, 요약 작업은 이미 3번 시도했다
        long deletedArticle = insertArticle(newMember(), "PENDING", "WAITING");
        long deletedJob = insertJob(deletedArticle, "EXTRACT", 0);
        long summaryArticle = insertArticle(newMember(), "COMPLETED", "PENDING");
        long summaryJob = insertJob(summaryArticle, "SUMMARIZE", 3);
        jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        jobClaimService.claim(JobType.SUMMARIZE, "worker-2").orElseThrow();
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", deletedArticle).update();

        // when: 요약 점유 시간(30분)까지 지나 복구한다
        testClock.advance(Duration.ofMinutes(31));
        leaseRecoveryService.recoverExpired();

        // then
        assertThat(job(deletedJob).get("status")).isEqualTo("CANCELLED");
        assertThat(job(deletedJob).get("error_type")).isEqualTo("CANCELLED_BY_DELETE");
        assertThat(job(summaryJob).get("status")).isEqualTo("FAILED");
        assertThat(articleStatus(summaryArticle)).isEqualTo("COMPLETED/FAILED");
    }

    @Test
    void 요약_도중_이용이_중지되고_서버가_꺼지면_복구_뒤에도_다시_허용될_때까지_가져가지_않는다() {
        Long member = newMember();
        long articleId = insertArticle(member, "COMPLETED", "PENDING");
        long jobId = insertJob(articleId, "SUMMARIZE", 0);
        jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        setUserStatus(member, "SUSPENDED");

        // when: 점유 시간이 지나 복구하고 재시도 시각도 지난다
        testClock.advance(Duration.ofMinutes(31));
        leaseRecoveryService.recoverExpired();
        testClock.advance(Duration.ofMinutes(2));

        // then: 대기로 돌아갔지만 가져가지 않고, 다시 허용하면 가져간다
        assertThat(job(jobId).get("status")).isEqualTo("PENDING");
        assertThat(articleStatus(articleId)).isEqualTo("COMPLETED/PENDING");
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
        setUserStatus(member, "APPROVED");
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow().id()).isEqualTo(jobId);
    }

    @Test
    void 만료된_자동_요약은_다음_일괄_처리_시간대로_미루고_수동_실행은_미루지_않는다() {
        // given: 자동·수동 요약을 가져간 채 서버가 꺼졌다
        long autoJob = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING"), "SUMMARIZE", 0);
        long manualJob = insertJob(insertArticle(newMember(), "COMPLETED", "PENDING"), "SUMMARIZE", 0);
        jdbcClient.sql("UPDATE jobs SET run_mode = 'MANUAL' WHERE id = :id").param("id", manualJob).update();
        jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        jobClaimService.claim(JobType.SUMMARIZE, "worker-2").orElseThrow();
        // 한국 시각 정오(01:00~07:00 밖)에 복구한다
        LeaseRecoveryService outsideWindow = new LeaseRecoveryService(leaseRecoveryRepository, jobFailureRepository,
                new BatchWindow(LocalTime.of(1, 0), LocalTime.of(7, 0)),
                Clock.fixed(Instant.parse("2100-01-01T03:00:00Z"), ZoneOffset.UTC));

        // when
        outsideWindow.recoverExpired();

        // then: 자동은 다음 날 01:00(한국 시각), 수동은 1분 뒤
        assertThat(((Timestamp) job(autoJob).get("next_retry_at")).toInstant())
                .isEqualTo(Instant.parse("2100-01-01T16:00:00Z"));
        assertThat(((Timestamp) job(manualJob).get("next_retry_at")).toInstant())
                .isEqualTo(Instant.parse("2100-01-01T03:01:00Z"));
    }

    private Long newMember() {
        String username = "l" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
                        SELECT status, attempt_count, next_retry_at, lock_token, error_type FROM jobs WHERE id = :id
                        """)
                .param("id", jobId).query().singleRow();
    }

    private String articleStatus(long articleId) {
        return jdbcClient.sql("SELECT extract_status || '/' || summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }
}
