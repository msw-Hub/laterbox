package com.laterbox.user.service;

import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 관리자·데모 계정이 재기동마다 늘어나거나, 비밀번호가 평문으로 저장되거나, 같은 아이디가 두 번 들어가는 사고를 막는다.
 */
class AccountInitializerTest extends IntegrationTestSupport {

    @Autowired
    AccountInitializer accountInitializer;

    @Autowired
    UserRepository userRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void 관리자_비밀번호는_해시로_저장되고_원래_비밀번호로_검증된다() {
        // given
        User admin = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow();

        // when
        String hash = admin.getPasswordHash();

        // then
        assertThat(hash).isNotEqualTo(ADMIN_PASSWORD).startsWith("$2");
        assertThat(passwordEncoder.matches(ADMIN_PASSWORD, hash)).isTrue();
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.getStatus()).isEqualTo(UserStatus.APPROVED);
    }

    @Test
    void 다시_기동해도_관리자와_데모_계정이_늘지_않는다() {
        // given: 기동할 때 이미 한 번 실행됐다

        // when
        accountInitializer.run(null);

        // then
        assertThat(countByRole(UserRole.ADMIN)).isEqualTo(1);
        assertThat(countByRole(UserRole.DEMO)).isEqualTo(1);
    }

    @Test
    void 같은_아이디는_두_번_저장되지_않는다() {
        // given
        User duplicate = User.create(ADMIN_USERNAME, "hash", "다른 사람",
                UserRole.MEMBER, UserStatus.PENDING, Instant.now());

        // when, then
        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long countByRole(UserRole role) {
        long count = 0;
        for (User user : userRepository.findAll()) {
            if (user.getRole() == role) {
                count++;
            }
        }
        return count;
    }
}
