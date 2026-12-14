package com.laterbox.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 테스트와 개발용 실행(bootTestRun)에서 쓰는 PostgreSQL 컨테이너 설정.
 * 태그는 운영과 같은 postgres:18.7로 고정한다(docs/TECH.md 3절).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

    // @ServiceConnection이 spring.datasource.* 값을 컨테이너 정보로 대신 채운다
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:18.7");
    }
}
