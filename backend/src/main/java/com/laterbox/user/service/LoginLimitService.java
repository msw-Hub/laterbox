package com.laterbox.user.service;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.user.domain.repository.RequestLimitRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 로그인 실패 제한 (PRD SEC-02, SEC-10). 계정과 IP를 따로 세고, 둘 중 하나라도 막히면 맞는 비밀번호도 429다.
 * 없는 아이디도 입력한 아이디로 똑같이 세어 응답으로 아이디 존재가 드러나지 않게 한다.
 */
@Slf4j
@Service
@EnableConfigurationProperties(LoginLimitProperties.class)
public class LoginLimitService {

    static final String LOGIN_ACCOUNT = "LOGIN_ACCOUNT";
    static final String LOGIN_IP = "LOGIN_IP";
    private static final int MAX_KEY_LENGTH = 100; // request_limits.limit_key 길이

    private final RequestLimitRepository requestLimitRepository;
    private final LoginLimitProperties properties;
    private final Clock clock;

    public LoginLimitService(RequestLimitRepository requestLimitRepository, LoginLimitProperties properties,
                             Clock clock) {
        this.requestLimitRepository = requestLimitRepository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 계정이나 IP가 막혀 있으면 429로 끝낸다. 막힌 동안에는 아무것도 쓰지 않는다.
     */
    public void checkNotBlocked(String clientIp, String username) {
        Instant now = Instant.now(clock);
        if (requestLimitRepository.isBlocked(LOGIN_IP, clientIp, now)) {
            throw new BusinessException(ErrorCode.LOGIN_RATE_LIMITED, "IP 차단 중");
        }
        if (isCountable(username) && requestLimitRepository.isBlocked(LOGIN_ACCOUNT, username, now)) {
            throw new BusinessException(ErrorCode.LOGIN_RATE_LIMITED, "계정 차단 중");
        }
    }

    /**
     * 로그인 실패(INVALID_CREDENTIALS)를 계정과 IP에 하나씩 센다.
     * 바깥 트랜잭션은 실패 응답으로 롤백되고 읽기 전용이기도 하므로, 새 트랜잭션에서 바로 반영한다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String clientIp, String username) {
        // 1. 세는 시간의 시작과 차단이 풀릴 시각을 지금 기준으로 정한다
        Instant now = Instant.now(clock);
        Instant windowStart = now.minus(properties.window());
        Instant blockUntil = now.plus(properties.block());

        // 2. IP와 계정을 각각 센다. 아이디가 비었거나 너무 길면 계정으로는 세지 않는다
        requestLimitRepository.increase(LOGIN_IP, clientIp, now, windowStart, properties.ipMaxFailures(), blockUntil);
        if (isCountable(username)) {
            requestLimitRepository.increase(LOGIN_ACCOUNT, username, now, windowStart,
                    properties.accountMaxFailures(), blockUntil);
        }
    }

    /**
     * 세는 시간과 차단이 모두 끝나고 보관 시간이 지난 기록을 지운다(PRD 6.4, docs/ERD.md 4·5절).
     */
    @Transactional
    @Scheduled(cron = "${laterbox.login-limit.cleanup-cron}", zone = "Asia/Seoul")
    public int deleteFinishedRecords() {
        // 1. 보관 시간만큼 앞선 기준 시각을 정한다
        Instant cutoff = Instant.now(clock).minus(properties.retention());
        Instant windowCutoff = cutoff.minus(properties.window());

        // 2. 계정과 IP 기록을 지운다
        int deleted = requestLimitRepository.deleteFinished(LOGIN_IP, windowCutoff, cutoff)
                + requestLimitRepository.deleteFinished(LOGIN_ACCOUNT, windowCutoff, cutoff);
        log.info("끝난 로그인 실패 기록을 지웠습니다 deleted={}", deleted);
        return deleted;
    }

    private static boolean isCountable(String username) {
        return username != null && !username.isBlank() && username.length() <= MAX_KEY_LENGTH;
    }
}
