package com.laterbox.job;

import com.laterbox.global.config.CircuitBreakerProperties;
import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.domain.repository.CircuitBreakerRepository;
import com.laterbox.job.domain.repository.JobClaimRepository;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AI 타임아웃 회로 차단(PRD 4.5, Task 069). 막는 사고:
 * 아직 추론 중일 수 있는 모델에 새 요약이 겹치는 것, 서버를 다시 켜면 정지가 풀리는 것,
 * 요약 정지가 본문 수집까지 멈추는 것, 뒤늦은 보고가 이미 열린 차단을 줄이는 것.
 */
class CircuitBreakerIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobFailureService jobFailureService;

    @Autowired
    CircuitBreakerService circuitBreakerService;

    @Autowired
    JobClaimRepository jobClaimRepository;

    @Autowired
    BatchWindow batchWindow;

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
    void 타임아웃_뒤_10분_동안은_서버를_다시_켜도_요약을_가져가지_않고_본문_수집은_계속한다() {
        // given: 요약을 가져갔고, 수동 실행 요약과 수집 작업이 기다린다
        insertJob(insertArticle("COMPLETED", "PENDING"), "SUMMARIZE", "AUTO");
        ClaimedJob first = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        long manual = insertJob(insertArticle("COMPLETED", "PENDING"), "SUMMARIZE", "MANUAL");
        long extract = insertJob(insertArticle("PENDING", "WAITING"), "EXTRACT", "AUTO");

        // when
        jobFailureService.fail(first, "MODEL_TIMEOUT", "20분 제한");

        // then: 수동 실행도 막고 시도 횟수는 그대로다. 수집은 가져간다
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
        assertThat(jdbcClient.sql("SELECT attempt_count FROM jobs WHERE id = :id").param("id", manual)
                .query(Integer.class).single()).isEqualTo(0);
        assertThat(jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow().id()).isEqualTo(extract);

        // then: 다시 켠 서버처럼 새로 만든 서비스도 끝 시각 직전까지 막힌다
        CircuitBreakerService newBreaker = new CircuitBreakerService(new CircuitBreakerRepository(jdbcClient),
                new CircuitBreakerProperties(Duration.ofMinutes(10)));
        JobClaimService restarted = new JobClaimService(jobClaimRepository, batchWindow, newBreaker, testClock);
        testClock.advance(Duration.ofMinutes(10).minusSeconds(1));
        assertThat(restarted.claim(JobType.SUMMARIZE, "worker-2")).isEmpty();

        // then: 정확히 10분이 되면 다시 가져간다
        testClock.advance(Duration.ofSeconds(1));
        assertThat(restarted.claim(JobType.SUMMARIZE, "worker-2")).isPresent();
    }

    @Test
    void 타임아웃이_아닌_모델_오류는_요약을_멈추지_않는다() {
        insertJob(insertArticle("COMPLETED", "PENDING"), "SUMMARIZE", "AUTO");
        ClaimedJob first = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        insertJob(insertArticle("COMPLETED", "PENDING"), "SUMMARIZE", "AUTO");

        jobFailureService.fail(first, "MODEL_ERROR", "모델 오류");

        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isPresent();
    }

    @Test
    void 늦은_보고나_삭제된_글의_타임아웃도_요약을_멈춘다() {
        // given: 요약을 가져간 뒤 글이 삭제됐다
        long articleId = insertArticle("COMPLETED", "PENDING");
        insertJob(articleId, "SUMMARIZE", "AUTO");
        ClaimedJob claimed = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();
        ClaimedJob old = new ClaimedJob(claimed.id(), claimed.articleId(), claimed.jobType(), UUID.randomUUID(),
                claimed.attemptCount(), claimed.leaseUntil(), claimed.runMode());

        // when, then: 번호표가 다른 늦은 보고
        assertThat(jobFailureService.fail(old, "MODEL_TIMEOUT", "20분 제한")).isEqualTo(FailureOutcome.STALE);
        assertThat(circuitBreakerService.summaryOpenUntil(testClock.instant())).isPresent();

        // when, then: 삭제된 글(차단을 비우고 다시 확인)
        jdbcClient.sql("DELETE FROM circuit_breakers").update();
        assertThat(jobFailureService.fail(claimed, "MODEL_TIMEOUT", "20분 제한"))
                .isEqualTo(FailureOutcome.CANCELLED_DELETED);
        assertThat(circuitBreakerService.summaryOpenUntil(testClock.instant())).isPresent();
    }

    @Test
    void 더_이른_시각의_보고는_열린_차단을_줄이지_않는다() {
        Instant now = testClock.instant();
        circuitBreakerService.openSummary("MODEL_TIMEOUT", now);

        circuitBreakerService.openSummary("MODEL_TIMEOUT", now.minus(Duration.ofMinutes(5)));

        assertThat(circuitBreakerService.summaryOpenUntil(now)).contains(now.plus(Duration.ofMinutes(10)));
    }

    private long insertArticle(String extractStatus, String summaryStatus) {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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

    private long insertJob(long articleId, String jobType, String runMode) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, 'PENDING', :runMode, 0, :now, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType).param("runMode", runMode)
                .param("now", Timestamp.from(testClock.instant()))
                .query(Long.class).single();
    }
}
