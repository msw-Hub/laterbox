package com.laterbox.user.service;

import com.laterbox.article.service.DemoArticleSeedService;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

/**
 * 관리자 아이디를 demo로 설정하면 관리자가 데모 아이디를 차지해 데모 계정이 조용히 사라지는 사고를 막는다(Task 022 검수 지적).
 */
class AccountInitializerUnitTest {

    @Test
    void 관리자_아이디가_demo이면_기동을_멈춘다() {
        // given
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);
        AdminAccountProperties properties = new AdminAccountProperties("demo", "admin-pass-1234", "관리자");
        AccountInitializer initializer = new AccountInitializer(userRepository, new BCryptPasswordEncoder(),
                properties, Clock.systemUTC(), mock(DemoArticleSeedService.class));

        // when, then
        assertThatThrownBy(() -> initializer.run(null)).isInstanceOf(IllegalStateException.class);
        verify(userRepository, never()).save(any());
    }
}
