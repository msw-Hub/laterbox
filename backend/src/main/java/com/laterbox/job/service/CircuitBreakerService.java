package com.laterbox.job.service;

import com.laterbox.global.config.CircuitBreakerProperties;
import com.laterbox.job.domain.repository.CircuitBreakerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * AI 요약 회로 차단(PRD 4.5, Task 069). 모델 호출이 타임아웃되면 정해진 시간 동안 요약 작업을 가져가지 않는다.
 * 이전 추론이 끝났다는 보장이 아니라, 아직 돌고 있을 수 있는 모델에 새 요청이 겹칠 위험을 줄이는 장치다.
 * 상태는 DB에만 두어 서버를 다시 켜도 남은 시간 동안 유지된다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(CircuitBreakerProperties.class)
@Transactional(readOnly = true)
public class CircuitBreakerService {

    private static final String AI_SUMMARY = "AI_SUMMARY"; // circuit_breakers의 행 이름

    private final CircuitBreakerRepository circuitBreakerRepository;
    private final CircuitBreakerProperties properties;

    /** now부터 설정한 시간 동안 요약을 멈춘다. 부르는 쪽 트랜잭션이 있으면 함께 반영된다. */
    @Transactional
    public void openSummary(String errorType, Instant now) {
        Instant openUntil = now.plus(properties.openDuration());
        circuitBreakerRepository.open(AI_SUMMARY, openUntil, errorType, now);
        log.warn("요약 회로 차단: errorType={}, openUntil={}", errorType, openUntil);
    }

    /**
     * 지금 요약이 멈춰 있으면 다시 시작할 시각을, 아니면 빈 값을 돌려준다. 관리 API의 상태 조회(Task 070)에도 쓴다.
     */
    public Optional<Instant> summaryOpenUntil(Instant now) {
        return circuitBreakerRepository.findOpenUntil(AI_SUMMARY, now);
    }
}
