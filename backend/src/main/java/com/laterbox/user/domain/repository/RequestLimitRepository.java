package com.laterbox.user.domain.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 요청 횟수 제한 기록(request_limits). 동시에 실패해도 횟수가 빠지지 않게 한 문장으로 올린다(docs/ERD.md 3·5절).
 */
@Repository
public class RequestLimitRepository {

    private final JdbcClient jdbcClient;

    public RequestLimitRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 지금 막혀 있는지 본다. 읽기만 한다.
     */
    public boolean isBlocked(String limitType, String limitKey, Instant now) {
        Integer count = jdbcClient.sql("""
                        SELECT count(*) FROM request_limits
                        WHERE limit_type = :type AND limit_key = :key AND blocked_until > :now
                        """)
                .param("type", limitType)
                .param("key", limitKey)
                .param("now", toTimestamp(now))
                .query(Integer.class)
                .single();
        return count > 0;
    }

    /**
     * 실패를 하나 센다. 세는 시간이 지났으면 1부터 다시 세고, 허용 횟수에 닿으면 차단 시각을 적는다.
     * 예: 허용 5회, 이번 구간 4회 → 5회가 되고 blocked_until = now + 차단 시간
     */
    public void increase(String limitType, String limitKey, Instant now, Instant windowStart,
                         int maxCount, Instant blockUntil) {
        jdbcClient.sql("""
                        INSERT INTO request_limits (limit_type, limit_key, count, window_started_at, blocked_until, updated_at)
                        VALUES (:type, :key, 1, :now, CASE WHEN 1 >= :max THEN :blockUntil END, :now)
                        ON CONFLICT (limit_type, limit_key) DO UPDATE SET
                            count = CASE WHEN request_limits.window_started_at <= :windowStart
                                         THEN 1 ELSE request_limits.count + 1 END,
                            window_started_at = CASE WHEN request_limits.window_started_at <= :windowStart
                                                     THEN :now ELSE request_limits.window_started_at END,
                            blocked_until = CASE WHEN (CASE WHEN request_limits.window_started_at <= :windowStart
                                                            THEN 1 ELSE request_limits.count + 1 END) >= :max
                                                 THEN :blockUntil ELSE request_limits.blocked_until END,
                            updated_at = :now
                        """)
                .param("type", limitType)
                .param("key", limitKey)
                .param("now", toTimestamp(now))
                .param("windowStart", toTimestamp(windowStart))
                .param("max", maxCount)
                .param("blockUntil", toTimestamp(blockUntil))
                .update();
    }

    /**
     * 막혀 있지 않을 때만 하나 센다. 센 행 수(1)를 돌려주고, 이미 막혀 있으면 쓰지 않고 0을 돌려준다.
     * 같은 키로 동시에 들어온 요청은 행 잠금 뒤 WHERE를 다시 보므로, 앞 요청이 차단을 걸면 뒤 요청은 0이 된다.
     * 예: 허용 5회에서 동시 요청 8개 → 5개만 1, 3개는 0 (PR #51 검수)
     */
    public int increaseUnlessBlocked(String limitType, String limitKey, Instant now, Instant windowStart,
                                     int maxCount, Instant blockUntil) {
        return jdbcClient.sql("""
                        INSERT INTO request_limits (limit_type, limit_key, count, window_started_at, blocked_until, updated_at)
                        VALUES (:type, :key, 1, :now, CASE WHEN 1 >= :max THEN :blockUntil END, :now)
                        ON CONFLICT (limit_type, limit_key) DO UPDATE SET
                            count = CASE WHEN request_limits.window_started_at <= :windowStart
                                         THEN 1 ELSE request_limits.count + 1 END,
                            window_started_at = CASE WHEN request_limits.window_started_at <= :windowStart
                                                     THEN :now ELSE request_limits.window_started_at END,
                            blocked_until = CASE WHEN (CASE WHEN request_limits.window_started_at <= :windowStart
                                                            THEN 1 ELSE request_limits.count + 1 END) >= :max
                                                 THEN :blockUntil ELSE request_limits.blocked_until END,
                            updated_at = :now
                        WHERE request_limits.blocked_until IS NULL OR request_limits.blocked_until <= :now
                        """)
                .param("type", limitType)
                .param("key", limitKey)
                .param("now", toTimestamp(now))
                .param("windowStart", toTimestamp(windowStart))
                .param("max", maxCount)
                .param("blockUntil", toTimestamp(blockUntil))
                .update();
    }

    /**
     * 세는 시간과 차단이 모두 끝난 지 오래된 기록을 지우고 지운 수를 돌려준다(PRD 6.4).
     * windowCutoff 이전에 세기 시작했고, 차단이 없거나 blockCutoff 이전에 풀린 행이 대상이다.
     */
    public int deleteFinished(String limitType, Instant windowCutoff, Instant blockCutoff) {
        return jdbcClient.sql("""
                        DELETE FROM request_limits
                        WHERE limit_type = :type
                          AND window_started_at < :windowCutoff
                          AND (blocked_until IS NULL OR blocked_until < :blockCutoff)
                        """)
                .param("type", limitType)
                .param("windowCutoff", toTimestamp(windowCutoff))
                .param("blockCutoff", toTimestamp(blockCutoff))
                .update();
    }

    // PostgreSQL 드라이버는 Instant를 바로 받지 않아 OffsetDateTime으로 넘긴다
    private static OffsetDateTime toTimestamp(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
