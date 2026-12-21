package com.laterbox.job.domain.repository;

import com.laterbox.job.dto.ManualRunResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/**
 * 수동 AI 요약 실행의 작업 SQL(PRD 4.3 "수동 실행", Task 070). 모두 부르는 쪽이 글 행을 잠근 트랜잭션에서 실행한다.
 * 작업 상태를 바꾸는 다른 흐름(가져오기, 결과 반영, 실패, 만료 복구, 삭제)은 모두 글 행을 잠그거나 고치므로,
 * 글 행을 잠근 동안에는 그 글의 작업 상태가 바뀌어 확정되지 않는다.
 */
@Repository
@RequiredArgsConstructor
public class ManualRunRepository {

    private final JdbcClient jdbcClient;

    /**
     * 대기 중인 요약 작업을 수동 실행으로 바꾸고 지금부터 가져갈 수 있게 한다. 시도 횟수는 그대로 둔다.
     * 바꾼 작업 ID를 돌려주고, 대기 작업이 없으면 빈 값이다. 실행 중인 행은 조건에 맞지 않아 잠그지 않는다:
     * 결과 반영은 작업과 글을 함께 잠그므로, 글을 잠근 채 실행 중 작업까지 잠그려 하면 교착 상태가 될 수 있다.
     */
    public Optional<Long> makePendingManual(Long articleId, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET run_mode = 'MANUAL', next_retry_at = :now, updated_at = :now
                         WHERE article_id = :articleId AND job_type = 'SUMMARIZE' AND status = 'PENDING'
                        RETURNING id
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional();
    }

    /** 실행 중인 요약 작업을 잠그지 않고 읽는다. 없으면 빈 값이다. 돌려주는 paused는 항상 false다. */
    public Optional<ManualRunResult> findProcessing(Long articleId) {
        return jdbcClient.sql("""
                        SELECT id, status, run_mode FROM jobs
                         WHERE article_id = :articleId AND job_type = 'SUMMARIZE' AND status = 'PROCESSING'
                        """)
                .param("articleId", articleId)
                .query((rs, rowNum) -> new ManualRunResult(rs.getLong("id"), rs.getString("status"),
                        rs.getString("run_mode"), false))
                .optional();
    }

    /**
     * 수동 실행 요약 작업을 새로 만들고 ID를 돌려준다. 살아 있는 작업이 이미 있으면 만들지 않고 빈 값이다
     * (부분 유니크 인덱스 ux_jobs_article_type_active).
     */
    public Optional<Long> insertManual(Long articleId, Instant now) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, 'SUMMARIZE', 'PENDING', 'MANUAL', 0, :now, :now, :now)
                        ON CONFLICT (article_id, job_type) WHERE status IN ('PENDING', 'PROCESSING') DO NOTHING
                        RETURNING id
                        """)
                .param("articleId", articleId)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional();
    }

    /** 글 주인이 승인 상태인지 본다. 아니면 가져오기 SQL이 그 작업을 건너뛴다(PRD 4.3). */
    public boolean isOwnerApproved(Long articleId) {
        return jdbcClient.sql("""
                        SELECT u.status = 'APPROVED'
                          FROM articles a
                          JOIN users u ON u.id = a.user_id
                         WHERE a.id = :articleId
                        """)
                .param("articleId", articleId)
                .query(Boolean.class)
                .single();
    }
}
