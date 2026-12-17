package com.laterbox.infra.ollama;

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
}
