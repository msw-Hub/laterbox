package com.laterbox;

import com.laterbox.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 설정이나 의존성 충돌로 앱이 실제 PostgreSQL에 붙지 못하는데 모르고 넘어가는 사고를 막는다.
 */
class BackendApplicationTests extends IntegrationTestSupport {

    @Autowired
    JdbcClient jdbcClient;

    @Test
    void 애플리케이션이_실제_PostgreSQL로_기동된다() {
        // given
        // when
        String version = jdbcClient.sql("SELECT version()").query(String.class).single();

        // then
        assertThat(version).contains("PostgreSQL 18");
    }
}
