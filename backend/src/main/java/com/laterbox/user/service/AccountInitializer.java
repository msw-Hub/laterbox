package com.laterbox.user.service;

import com.laterbox.article.service.DemoArticleSeedService;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.domain.rule.PasswordRule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;

/**
 * 서버가 켜질 때 관리자와 데모 계정, 데모 예시 글을 준비한다. 이미 있으면 건드리지 않아 다시 켜도 중복되지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(AdminAccountProperties.class)
public class AccountInitializer implements ApplicationRunner {

    public static final String DEMO_USERNAME = "demo";   // docs/API.md 데모 로그인 응답
    public static final String DEMO_NAME = "데모 사용자";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminAccountProperties adminProperties;
    private final Clock clock;
    private final DemoArticleSeedService demoArticleSeedService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // 1. 관리자와 데모 계정을 준비한다
        createAdminIfMissing();
        createDemoIfMissing();

        // 2. 데모 계정에 예시 글을 넣는다. 계정을 만든 뒤여야 하므로 같은 실행 안에서 이어서 부른다(PRD 2장, Task 075).
        //    user가 article 서비스를 부르는 것은 이곳 하나다. article은 user 쪽 코드를 부르지 않아(사용자 ID는 세션에서,
        //    회원 상태는 작업 큐 SQL이 users 테이블을 직접 읽는다) 순환이 생기지 않는다. 생기더라도 스프링이 순환 참조를
        //    기본으로 막아(spring.main.allow-circular-references=false) 기동이 실패하므로 조용히 넘어가지 않는다
        //    (PR #119 검수 [1])
        Long demoUserId = userRepository.findByUsername(DEMO_USERNAME).orElseThrow().getId();
        demoArticleSeedService.seed(demoUserId);
    }

    /**
     * 관리자가 없으면 설정값으로 만든다. 설정이 비어 있으면 만들지 않고 알린다.
     */
    private void createAdminIfMissing() {
        // 1. 관리자가 이미 있으면 설정이 바뀌었어도 그대로 둔다
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            return;
        }

        // 2. 설정이 없으면 관리자 없이 띄운다. 데모와 회원 기능은 그대로 쓸 수 있다
        if (!adminProperties.isConfigured()) {
            log.warn("관리자 계정 설정(ADMIN_USERNAME, ADMIN_PASSWORD, ADMIN_NAME)이 비어 있어 관리자를 만들지 않았습니다");
            return;
        }

        // 3. 데모 아이디를 관리자가 차지하면 데모 계정을 만들 수 없으므로 설정 오류로 본다
        if (DEMO_USERNAME.equals(adminProperties.username())) {
            throw new IllegalStateException("관리자 아이디로 데모 계정 아이디(demo)를 쓸 수 없습니다");
        }

        // 4. 잘라 쓰면 안 되는 길이는 설정 오류로 보고 기동을 멈춘다(SEC-01)
        if (!PasswordRule.fitsBcrypt(adminProperties.password())) {
            throw new IllegalStateException("관리자 비밀번호가 UTF-8 72바이트를 넘습니다");
        }

        // 5. 해시해서 저장한다
        String hash = passwordEncoder.encode(adminProperties.password());
        userRepository.save(User.create(adminProperties.username(), hash, adminProperties.name(),
                UserRole.ADMIN, UserStatus.APPROVED, Instant.now(clock)));
        log.info("관리자 계정을 만들었습니다");
    }

    /**
     * 데모 계정이 없으면 만든다. 데모는 비밀번호로 로그인하지 않으므로 아무도 모르는 임의 값을 해시해 둔다.
     */
    private void createDemoIfMissing() {
        // 1. 이미 있으면 그대로 둔다
        if (userRepository.existsByRole(UserRole.DEMO)) {
            return;
        }

        // 2. 임의의 32바이트를 비밀번호로 삼아 해시한다
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String hash = passwordEncoder.encode(HexFormat.of().formatHex(random));

        // 3. 승인된 데모 계정으로 저장한다
        userRepository.save(User.create(DEMO_USERNAME, hash, DEMO_NAME,
                UserRole.DEMO, UserStatus.APPROVED, Instant.now(clock)));
        log.info("데모 계정을 만들었습니다");
    }
}
