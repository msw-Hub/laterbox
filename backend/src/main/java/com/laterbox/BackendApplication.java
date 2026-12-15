package com.laterbox;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * laterbox 백엔드 시작점.
 * 로그인은 AuthService가 직접 확인하므로, Boot가 만드는 기본 사용자와 그 비밀번호 로그(SEC-08)를 끈다.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }

}
