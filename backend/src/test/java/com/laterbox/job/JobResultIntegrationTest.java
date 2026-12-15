package com.laterbox.job;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;
import com.laterbox.job.dto.CompletionOutcome;
import com.laterbox.job.service.JobClaimService;
import com.laterbox.job.service.JobResultService;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 결과 반영(PRD 4.3 fencing, 4.4, Task 038, DEVLOG Task 032 확정 시나리오). 막는 사고:
 * 점유 시간이 끝나 다시 실행된 작업에 이전 실행의 늦은 결과가 덮어써지는 것, 삭제한 글에 결과가 붙는 것,
 * 실행 중 이용 중지된 회원의 결과가 버려지는 것.
 */
class JobResultIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JobClaimService jobClaimService;

    @Autowired
    JobResultService jobResultService;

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
    void clearPendingJobs() {
        // 다른 테스트가 남긴 대기 작업이 가져오기 후보에 섞이지 않게 치운다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE status = 'PENDING'").update();
    }

    @Test
    void 점유가_끝나_다시_가져간_뒤에는_이전_실행의_결과가_0건_반영되고_새_실행만_반영된다() {
        // given: 첫 실행이 가져갔다가 점유 시간이 끝나 대기로 돌아가고(복구는 Task 040), 새 실행이 가져갔다
        long jobId = insertJob(insertArticle(newMember()), "EXTRACT");
        ClaimedJob old = jobClaimService.claim(JobType.EXTRACT, "worker-old").orElseThrow();
        jdbcClient.sql("UPDATE jobs SET status = 'PENDING', worker_id = NULL, lock_token = NULL, lease_until = NULL WHERE id = :id")
                .param("id", jobId).update();
        ClaimedJob current = jobClaimService.claim(JobType.EXTRACT, "worker-new").orElseThrow();

        // when, then: 이전 실행이 늦게 끝나면 아무것도 저장하지 않고, 작업은 새 실행 것 그대로
        assertThat(jobResultService.complete(old, writer)).isEqualTo(CompletionOutcome.STALE);
        assertThat(written).isEmpty();
        assertThat(jobStatus(jobId)).isEqualTo("PROCESSING");

        // when, then: 새 실행의 결과는 반영되고, 같은 결과를 다시 반영해도 두 번 저장되지 않는다
        assertThat(jobResultService.complete(current, writer)).isEqualTo(CompletionOutcome.COMPLETED);
        assertThat(jobResultService.complete(current, writer)).isEqualTo(CompletionOutcome.STALE);
        assertThat(written).containsExactly(current.articleId());
        assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
    }

    @Test
    void 다른_번호표로_반영하면_0건이다() {
        long jobId = insertJob(insertArticle(newMember()), "EXTRACT");
        ClaimedJob claimed = jobClaimService.claim(JobType.EXTRACT, "worker-1").orElseThrow();
        ClaimedJob forged = new ClaimedJob(claimed.id(), claimed.articleId(), claimed.jobType(), UUID.randomUUID(),
                claimed.attemptCount(), claimed.leaseUntil(), claimed.runMode());

        assertThat(jobResultService.complete(forged, writer)).isEqualTo(CompletionOutcome.STALE);
        assertThat(written).isEmpty();
        assertThat(jobStatus(jobId)).isEqualTo("PROCESSING");
    }

    @Test
    void 요약_도중_글이_삭제되면_결과를_버리고_작업을_취소한다() {
        long articleId = insertArticle(newMember());
        long jobId = insertJob(articleId, "SUMMARIZE");
        ClaimedJob claimed = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();

        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", articleId).update();

        assertThat(jobResultService.complete(claimed, writer)).isEqualTo(CompletionOutcome.CANCELLED_DELETED);
        assertThat(written).isEmpty();
        assertThat(jobStatus(jobId)).isEqualTo("CANCELLED");
        assertThat(jdbcClient.sql("SELECT error_type FROM jobs WHERE id = :id").param("id", jobId)
                .query(String.class).single()).isEqualTo("CANCELLED_BY_DELETE");
    }

    @Test
    void 요약_도중_이용이_중지돼도_결과는_한_번_반영되고_다시_허용해도_작업은_하나다() {
        // given: 요약을 가져간 뒤 이용을 중지했다(시나리오 E4). 결과 반영 뒤 다시 허용해도 작업이 하나뿐인지 본다(E8)
        Long member = newMember();
        long articleId = insertArticle(member);
        long jobId = insertJob(articleId, "SUMMARIZE");
        ClaimedJob claimed = jobClaimService.claim(JobType.SUMMARIZE, "worker-1").orElseThrow();
        setUserStatus(member, "SUSPENDED");

        // when, then: 중지 중에 끝나도 결과를 반영한다
        assertThat(jobResultService.complete(claimed, writer)).isEqualTo(CompletionOutcome.COMPLETED);
        setUserStatus(member, "APPROVED");

        // then: 결과는 한 번, 그 글의 요약 작업은 하나뿐이고 다시 가져갈 것도 없다
        assertThat(written).containsExactly(articleId);
        assertThat(jobStatus(jobId)).isEqualTo("COMPLETED");
        assertThat(jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'SUMMARIZE'")
                .param("id", articleId).query(Long.class).single()).isEqualTo(1);
        assertThat(jobClaimService.claim(JobType.SUMMARIZE, "worker-1")).isEmpty();
    }

    private Long newMember() {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now())).getId();
    }

    private void setUserStatus(Long userId, String status) {
        jdbcClient.sql("UPDATE users SET status = :status WHERE id = :id")
                .param("status", status).param("id", userId).update();
    }

    // 수집은 끝난 글. 수집·요약 작업 어느 쪽을 가져가도 4.2 표의 실행 중 행이 된다
    private long insertArticle(Long userId) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', 'COMPLETED', 'PENDING', 'NONE', false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).query(Long.class).single();
    }

    private long insertJob(long articleId, String jobType) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, 'PENDING', 'AUTO', 0, :now, now(), now())
                        RETURNING id
                        """)
                .param("articleId", articleId).param("type", jobType)
                .param("now", java.sql.Timestamp.from(testClock.instant()))
                .query(Long.class).single();
    }

    private String jobStatus(long jobId) {
        return jdbcClient.sql("SELECT status FROM jobs WHERE id = :id").param("id", jobId).query(String.class).single();
    }
}
