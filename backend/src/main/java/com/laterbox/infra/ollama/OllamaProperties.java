package com.laterbox.infra.ollama;

import com.laterbox.job.domain.enums.JobType;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 로컬 LLM(Ollama) 호출 설정(PRD 4.3, 6.3). 테스트는 짧은 값으로 객체를 직접 만들어 넘긴다.
 */
@ConfigurationProperties(prefix = "laterbox.ollama")
public record OllamaProperties(
        String baseUrl,   // Docker 네트워크 안의 Ollama 주소
        String model,     // 요약에 쓰는 모델 이름
        Duration timeout, // 요청 하나의 전체 마감 시간(20분). 요약 점유 30분보다 짧아야 한다
        int numCtx,       // 모델이 한 번에 읽고 쓰는 토큰 수
        int numPredict,   // 출력 토큰 상한
        int maxInputChars, // 요약 입력으로 넣는 본문 앞부분 글자 수
        double temperature // 답의 무작위성. 지정하지 않으면 모델 기본값(gemma4는 1)이 쓰인다
) {

    public OllamaProperties {
        // 1. 마감 0은 JDK HTTP 클라이언트에서 "무제한"이라 설정 실수로 본다. 요약 점유 시간보다 길면
        //    AI가 아직 계산 중인 작업을 만료 복구가 다른 워커에 넘긴다(PRD 4.3)
        Duration lease = JobType.SUMMARIZE.getLease();
        if (timeout == null || timeout.isZero() || timeout.isNegative() || timeout.compareTo(lease) >= 0) {
            throw new IllegalArgumentException(
                    "laterbox.ollama.timeout은 0보다 크고 요약 점유 시간(" + lease + ")보다 짧아야 합니다: " + timeout);
        }
        // 2. 입력 글자 수가 0 이하면 본문 없이 요약을 부르게 된다
        if (maxInputChars <= 0) {
            throw new IllegalArgumentException("laterbox.ollama.max-input-chars는 0보다 커야 합니다: " + maxInputChars);
        }
    }
}
