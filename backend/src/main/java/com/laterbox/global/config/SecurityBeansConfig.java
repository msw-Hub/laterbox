package com.laterbox.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 여러 곳에서 함께 쓰는 비밀번호 해시기와 시계.
 */
@Configuration
public class SecurityBeansConfig {

    /**
     * 비밀번호 해시기 (PRD SEC-01: BCrypt).
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 현재 시각. 테스트에서 시각을 옮길 수 있게 주입받아 쓴다(backend.md 5절).
     */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
