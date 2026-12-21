package com.laterbox.job.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 작업 큐 관측 SQL(PRD 7.3, Task 070). 읽기만 한다.
 */
@Repository
@RequiredArgsConstructor
public class JobStatusRepository {

    private final JdbcClient jdbcClient;

    /** 유형·상태별 개수 한 줄. paused는 이용 중지 때문에 멈춘 대기 작업 묶음인지다. */
    public record StatusCount(String jobType, String status, boolean paused, long count) {
    }

    /** 실패 유형별 개수 한 줄. */
    public record ErrorCount(String errorType, long count) {
    }

    /**
     * 유형·상태별 작업 수를 센다. 대기 작업은 가져오기 SQL과 같은 조건(주인 APPROVED, 삭제 안 된 글)으로 나눈다:
     * 주인이 APPROVED가 아니면 paused 묶음이고, 삭제된 글의 대기 작업은 다음 가져오기에서 취소되므로 세지 않는다.
     * 한 문장으로 세어, 같은 작업이 대기와 멈춤 양쪽에 잡히지 않는다.
     */
    public List<StatusCount> countByTypeAndStatus() {
        return jdbcClient.sql("""
                        SELECT j.job_type, j.status,
                               (j.status = 'PENDING' AND u.status <> 'APPROVED') AS paused,
                               count(*) AS job_count
                          FROM jobs j
                          JOIN articles a ON a.id = j.article_id
                          JOIN users u ON u.id = a.user_id
                         WHERE j.status <> 'PENDING' OR a.deleted_at IS NULL
                         GROUP BY 1, 2, 3
                        """)
                .query((rs, rowNum) -> new StatusCount(rs.getString("job_type"), rs.getString("status"),
                        rs.getBoolean("paused"), rs.getLong("job_count")))
                .list();
    }

    /**
     * 최종 실패(FAILED) 작업을 오류 유형별로 센다. 재시도를 기다리는 작업의 오류는 넣지 않는다.
     * 오류 유형이 NULL인 행은 뺀다: 점유 만료로 최종 실패했거나 모르는 유형이면 NULL일 수 있어 담을 칸이 없다.
     * 그래서 이 값의 합은 FAILED 개수보다 작을 수 있다.
     */
    public List<ErrorCount> countFailedByErrorType() {
        return jdbcClient.sql("""
                        SELECT error_type, count(*) AS job_count FROM jobs
                         WHERE status = 'FAILED' AND error_type IS NOT NULL
                         GROUP BY error_type
                        """)
                .query((rs, rowNum) -> new ErrorCount(rs.getString("error_type"), rs.getLong("job_count")))
                .list();
    }
}
