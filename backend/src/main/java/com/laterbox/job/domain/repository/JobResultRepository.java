package com.laterbox.job.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 작업 결과 반영 SQL(PRD 4.3 결과 반영, 4.4). 모든 갱신은 번호표(lock_token) 조건을 건다(fencing).
 */
@Repository
@RequiredArgsConstructor
public class JobResultRepository {

    private final JdbcClient jdbcClient;

    /**
     * 이 실행이 아직 작업의 주인이면 작업과 글 행을 잠그고 글이 삭제됐는지 돌려준다. 주인이 아니면 빈 값이다.
     * 글 행도 잠그는 이유: 확인한 뒤 결과를 쓰기 전에 삭제가 끼어들어 삭제된 글에 결과가 붙는 것을 막는다.
     */
    public Optional<Boolean> lockIfOwner(Long jobId, UUID lockToken) {
        return jdbcClient.sql("""
                        SELECT a.deleted_at IS NOT NULL AS deleted
                          FROM jobs j
                          JOIN articles a ON a.id = j.article_id
                         WHERE j.id = :jobId AND j.status = 'PROCESSING' AND j.lock_token = :lockToken
                           FOR UPDATE OF j, a
                        """)
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .query(Boolean.class)
                .optional();
    }

    /** 번호표가 맞는 실행 중 작업을 완료로 바꾼다. 갱신 건수를 돌려준다. */
    public int complete(Long jobId, UUID lockToken, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET status = 'COMPLETED', updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }

    /** 번호표가 맞는 실행 중 작업을 글 삭제로 취소한다(오류 유형 CANCELLED_BY_DELETE, PRD 4.6). */
    public int cancelByDelete(Long jobId, UUID lockToken, Instant now) {
        return jdbcClient.sql("""
                        UPDATE jobs SET status = 'CANCELLED', error_type = 'CANCELLED_BY_DELETE', updated_at = :now
                         WHERE id = :jobId AND status = 'PROCESSING' AND lock_token = :lockToken
                        """)
                .param("now", Timestamp.from(now))
                .param("jobId", jobId)
                .param("lockToken", lockToken)
                .update();
    }
}
