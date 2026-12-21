package com.laterbox.user.service;

import com.laterbox.global.config.DailySaveLimitProperties;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.security.LoginUser;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.domain.rule.PasswordRule;
import com.laterbox.user.dto.response.AdminMeResponse;
import com.laterbox.user.dto.response.MeResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 로그인할 사용자를 확인하고, 로그인한 사용자 정보를 돌려준다.
 */
@Service
@Transactional(readOnly = true)
@EnableConfigurationProperties(DailySaveLimitProperties.class)
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final DailySaveLimitProperties dailySaveLimitProperties;
    private final LoginLimitService loginLimitService;
    private final String dummyHash; // 없는 아이디에도 해시 비교를 한 번 해서 응답 시간으로 아이디가 드러나지 않게 한다

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       DailySaveLimitProperties dailySaveLimitProperties, LoginLimitService loginLimitService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.dailySaveLimitProperties = dailySaveLimitProperties;
        this.loginLimitService = loginLimitService;
        this.dummyHash = passwordEncoder.encode("laterbox-dummy-password");
    }

    /**
     * 아이디와 비밀번호를 확인해 로그인할 사용자를 돌려준다.
     * 비밀번호가 틀리면 계정이 있든 없든, 상태가 무엇이든 같은 INVALID_CREDENTIALS다(PRD SEC-10, 2장).
     * 비밀번호가 맞을 때만 승인 대기·이용 중지를 알려 준다. INVALID_CREDENTIALS만 실패 횟수로 센다(docs/API.md 3.1).
     */
    public LoginUser authenticate(String username, String rawPassword, String clientIp) {
        // 1. 아이디와 비밀번호를 확인한다
        User user = checkPassword(username, rawPassword, clientIp);

        // 2. 비밀번호가 맞았으니 계정 상태를 알려 준다(PRD 2장)
        if (user.getStatus() == UserStatus.PENDING) {
            throw new BusinessException(ErrorCode.ACCOUNT_PENDING);
        }
        if (user.getStatus() == UserStatus.SUSPENDED) {
            throw new BusinessException(ErrorCode.ACCOUNT_SUSPENDED);
        }
        return toLoginUser(user);
    }

    /**
     * 세션을 만든 직후 계정이 아직 승인 상태인지 DB에서 다시 본다. 아니면 이용 중지·승인 대기 403이다.
     * 로그인이 상태를 읽은 뒤 비밀번호를 비교하는 사이 이용이 중지되면, 중지 쪽의 세션 삭제가 새 세션보다 먼저 끝날 수 있다.
     * 세션을 DB에 쓴 뒤 상태를 다시 읽으면, 두 순서가 어떻게 겹쳐도 한쪽이 상대의 변경을 본다(PR #52 검수).
     */
    @Transactional(readOnly = true)
    public void checkStillApproved(Long userId) {
        UserStatus status = userRepository.findStatusById(userId).orElse(UserStatus.SUSPENDED);
        if (status == UserStatus.PENDING) {
            throw new BusinessException(ErrorCode.ACCOUNT_PENDING, "로그인 직후 다시 본 상태가 승인 대기");
        }
        if (status != UserStatus.APPROVED) {
            throw new BusinessException(ErrorCode.ACCOUNT_SUSPENDED, "로그인 직후 다시 본 상태가 승인 아님");
        }
    }

    /**
     * 관리 포트 로그인: 관리자만 통과한다(PRD SEC-06).
     * 관리자가 아닌 계정은 비밀번호가 맞아도 로그인 실패와 같은 INVALID_CREDENTIALS이고 실패로 센다. 계정 상태도 알려 주지 않는다(docs/API.md 18).
     */
    public LoginUser authenticateAdmin(String username, String rawPassword, String clientIp) {
        // 1. 아이디와 비밀번호를 확인한다
        User user = checkPassword(username, rawPassword, clientIp);

        // 2. 관리자가 아니면 틀린 비밀번호와 똑같이 끝낸다
        if (user.getRole() != UserRole.ADMIN) {
            throw invalidCredentials(clientIp, username, "관리 포트에 관리자가 아닌 계정");
        }
        return toLoginUser(user);
    }

    /**
     * 데모 계정을 로그인할 사용자로 돌려준다(FR-01 원클릭 로그인).
     */
    public LoginUser demoUser() {
        User demo = userRepository.findByUsername(AccountInitializer.DEMO_USERNAME)
                .orElseThrow(() -> new IllegalStateException("데모 계정이 없습니다"));
        return toLoginUser(demo);
    }

    /**
     * 로그인한 사용자의 정보를 돌려준다. 계정이 지워졌으면 로그인이 풀린 것으로 본다.
     */
    public MeResponse findMe(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "세션의 사용자가 없음"));
        return MeResponse.from(user, dailySaveLimitProperties.limitOf(user.getRole()));
    }

    /**
     * 관리 포트에서 로그인한 관리자의 정보를 돌려준다.
     */
    public AdminMeResponse findAdminMe(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "세션의 사용자가 없음"));
        return AdminMeResponse.from(user);
    }

    // 아이디와 비밀번호가 맞는 계정을 찾는다. 틀리면 계정이 있든 없든 같은 INVALID_CREDENTIALS다
    private User checkPassword(String username, String rawPassword, String clientIp) {
        // 1. 72바이트를 넘는 비밀번호는 비교하지 않고 실패로 본다. BCrypt가 뒤를 버려 앞부분만 같은 비밀번호가 통과하는 것을 막는다(SEC-01)
        if (!PasswordRule.fitsBcrypt(rawPassword)) {
            throw invalidCredentials(clientIp, username, "비밀번호가 72바이트를 넘음");
        }

        // 2. 계정을 찾는다. 없어도 해시 비교는 한 번 한다
        Optional<User> found = userRepository.findByUsername(username);
        if (found.isEmpty()) {
            passwordEncoder.matches(rawPassword, dummyHash);
            throw invalidCredentials(clientIp, username, "없는 아이디");
        }
        User user = found.get();

        // 3. 비밀번호를 비교한다. 데모는 비밀번호로 로그인하지 않는다(임의 값이라 맞을 일도 없다)
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash()) || user.getRole() == UserRole.DEMO) {
            throw invalidCredentials(clientIp, username, "비밀번호 불일치");
        }
        return user;
    }

    // 실패를 센 뒤 INVALID_CREDENTIALS 예외를 만든다
    private BusinessException invalidCredentials(String clientIp, String username, String reason) {
        loginLimitService.recordFailure(clientIp, username);
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, reason);
    }

    private LoginUser toLoginUser(User user) {
        return new LoginUser(user.getId(), user.getUsername(), user.getRole());
    }
}
