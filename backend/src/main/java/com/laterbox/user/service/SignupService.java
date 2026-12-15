package com.laterbox.user.service;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.error.FieldBusinessException;
import com.laterbox.global.error.FieldErrorDetail;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.RequestLimitRepository;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.dto.request.SignupRequest;
import com.laterbox.user.dto.response.SignupResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 회원가입 신청 (PRD FR-14, SEC-10). 신청은 항상 회원·승인 대기로 만들고 로그인시키지 않는다.
 * 같은 IP의 신청 횟수와 승인 대기 인원으로 가입을 막는다. 횟수에는 실패한 신청도 들어간다.
 */
@Slf4j
@Service
@EnableConfigurationProperties(SignupLimitProperties.class)
public class SignupService {

    static final String SIGNUP_IP = "SIGNUP_IP";
    private static final String USERNAME_TAKEN_MESSAGE = "이미 사용 중인 아이디입니다. 다른 아이디를 입력해 주세요.";

    private final UserRepository userRepository;
    private final RequestLimitRepository requestLimitRepository;
    private final PasswordEncoder passwordEncoder;
    private final SignupLimitProperties properties;
    private final Clock clock;

    public SignupService(UserRepository userRepository, RequestLimitRepository requestLimitRepository,
                         PasswordEncoder passwordEncoder, SignupLimitProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.requestLimitRepository = requestLimitRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * IP가 막혀 있거나 승인 대기 인원이 다 찼으면 429로 끝낸다. 막힌 동안에는 아무것도 쓰지 않는다.
     */
    public void checkAvailable(String clientIp) {
        if (requestLimitRepository.isBlocked(SIGNUP_IP, clientIp, Instant.now(clock))) {
            throw new BusinessException(ErrorCode.SIGNUP_TEMPORARILY_UNAVAILABLE, "가입 IP 차단 중");
        }
        if (userRepository.countByStatus(UserStatus.PENDING) >= properties.maxPending()) {
            throw new BusinessException(ErrorCode.SIGNUP_TEMPORARILY_UNAVAILABLE, "승인 대기 인원 상한");
        }
    }

    /**
     * 신청 한 번을 IP에 센다. 입력 오류·아이디 중복으로 실패해도 남아야 하므로 새 트랜잭션에서 바로 반영한다.
     * 같은 IP의 동시 요청이 모두 checkAvailable을 지나도, 앞 요청이 차단을 걸었으면 여기서 세지 않고 429로 끝낸다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAttempt(String clientIp) {
        Instant now = Instant.now(clock);
        int counted = requestLimitRepository.increaseUnlessBlocked(SIGNUP_IP, clientIp, now,
                now.minus(properties.window()), properties.ipMaxRequests(), now.plus(properties.block()));
        if (counted == 0) {
            throw new BusinessException(ErrorCode.SIGNUP_TEMPORARILY_UNAVAILABLE, "가입 IP 차단 중(동시 요청)");
        }
    }

    /**
     * 회원·승인 대기 계정을 만든다. 같은 아이디가 동시에 들어와도 DB 유니크 제약으로 하나만 생긴다.
     */
    public SignupResponse signup(SignupRequest request) {
        // 1. 이미 쓰는 아이디면 저장하지 않고 409로 끝낸다(관리자·데모 포함)
        if (userRepository.findByUsername(request.username()).isPresent()) {
            throw usernameTaken(null);
        }

        // 2. 비밀번호는 해시로만 저장하고, 역할과 상태는 요청과 상관없이 정한다
        User user = User.create(request.username(), passwordEncoder.encode(request.password()), request.name(),
                UserRole.MEMBER, UserStatus.PENDING, Instant.now(clock));

        // 3. 1번 확인과 저장 사이에 같은 아이디가 먼저 저장되면 유니크 제약에 걸린다. 이것도 409다
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw usernameTaken(e);
        }
        log.info("회원가입 신청을 받았습니다 userId={}", user.getId());
        return SignupResponse.from(user);
    }

    /**
     * 세는 시간과 차단이 모두 끝나고 보관 시간이 지난 가입 기록을 지운다(PRD 6.4).
     */
    @Transactional
    @Scheduled(cron = "${laterbox.login-limit.cleanup-cron}", zone = "Asia/Seoul")
    public int deleteFinishedRecords() {
        Instant cutoff = Instant.now(clock).minus(properties.retention());
        int deleted = requestLimitRepository.deleteFinished(SIGNUP_IP, cutoff.minus(properties.window()), cutoff);
        log.info("끝난 가입 신청 기록을 지웠습니다 deleted={}", deleted);
        return deleted;
    }

    private static FieldBusinessException usernameTaken(Throwable cause) {
        FieldBusinessException exception = new FieldBusinessException(ErrorCode.USERNAME_ALREADY_EXISTS, "아이디 중복",
                new FieldErrorDetail("username", USERNAME_TAKEN_MESSAGE));
        if (cause != null) {
            exception.initCause(cause);
        }
        return exception;
    }
}
