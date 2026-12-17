package com.laterbox.job.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

/**
 * 회로 차단 SQL(PRD 4.5). 시각은 DB의 now()가 아니라 호출한 쪽이 넘긴 값을 쓴다(테스트에서 시계를 옮기기 위해).
 */
@Repository
@RequiredArgsConstructor
public class CircuitBreakerRepository {

    private final JdbcClient jdbcClient;

    /**
     * 차단을 연다. 행이 없으면 만들고, 있으면 더 늦은 끝 시각을 남긴다(GREATEST라 이미 열린 차단이 짧아지지 않는다).
     */
    public void open(String name, Instant openUntil, String errorType, Instant now) {
        jdbcClient.sql("""
                        INSERT INTO circuit_breakers (name, open_until, last_error_type, updated_at)
                        VALUES (:name, :openUntil, :errorType, :now)
                        ON CONFLICT (name) DO UPDATE
                           SET open_until = GREATEST(circuit_breakers.open_until, EXCLUDED.open_until),
                               last_error_type = EXCLUDED.last_error_type,
                               updated_at = EXCLUDED.updated_at
                        """)
                .param("name", name)
                .param("openUntil", Timestamp.from(openUntil))
                .param("errorType", errorType)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** now에 아직 열려 있으면 끝 시각을 돌려준다. 끝 시각과 같은 순간부터는 닫힌 것으로 본다. */
    public Optional<Instant> findOpenUntil(String name, Instant now) {
        return jdbcClient.sql("SELECT open_until FROM circuit_breakers WHERE name = :name AND open_until > :now")
                .param("name", name)
                .param("now", Timestamp.from(now))
                .query((rs, rowNum) -> rs.getTimestamp("open_until").toInstant())
                .optional();
    }
}
