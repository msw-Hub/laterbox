package com.laterbox.infra.ollama;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 로컬 LLM(Ollama) 호출. 주소는 설정값(내부 컨테이너)뿐이고 사용자 입력이 섞이지 않으므로
 * 외부 URL 전용인 SafeHttpClient(사설 주소를 막는다)를 거치지 않는다.
 */
@Slf4j
@Component
@EnableConfigurationProperties(OllamaProperties.class)
public class OllamaClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10); // 컨테이너가 꺼진 것을 빨리 알아챈다

    private final OllamaProperties properties;
    private final RestClient restClient;

    public OllamaClient(OllamaProperties properties) {
        this.properties = properties;

        // 1. 프록시를 타지 않는 HTTP/1.1 연결을 만든다
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .proxy(ProxySelector.of(null))
                .connectTimeout(CONNECT_TIMEOUT)
                .build();

        // 2. 답을 끝까지 받는 데 마감 시간을 건다. 지나면 연결을 끊는다
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());

        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /** 말 목록을 보내고 정한 모양(format)의 답을 받는다. 실패하면 {@link OllamaException}을 던진다. */
    public ChatResult chat(List<ChatMessage> messages, Map<String, Object> format) {
        ChatRequest request = new ChatRequest(properties.model(), messages, false, false, format,
                new ChatRequest.Options(properties.numCtx(), properties.numPredict(), properties.temperature()));

        // 1. 요청을 보내고 답을 다 받는다
        long startedAt = System.nanoTime();
        ChatResponse response;
        try {
            response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RuntimeException e) {
            // 2. 실패 이유를 나눈다. 원래 예외는 종류 이름만 남긴다(응답 내용이 섞일 수 있다)
            OllamaError error = classify(e, elapsedSince(startedAt));
            log.warn("AI 호출 실패: model={}, errorType={}, elapsedMs={}, cause={}",
                    properties.model(), error, elapsedSince(startedAt).toMillis(), e.getClass().getSimpleName());
            throw new OllamaException(error, "AI 호출에 실패했습니다: " + error);
        }
        Duration elapsed = elapsedSince(startedAt);

        // 3. 답이 비었으면 쓸 수 없는 출력이다
        if (response == null || response.message() == null
                || response.message().content() == null || response.message().content().isBlank()) {
            throw new OllamaException(OllamaError.MODEL_INVALID_OUTPUT, "AI 답이 비었습니다");
        }

        // 4. 토큰 수와 처리 시간을 남긴다(입력 길이 조정의 근거, PRD 6.3)
        int promptEvalCount = 0;
        if (response.promptEvalCount() != null) {
            promptEvalCount = response.promptEvalCount();
        }
        int evalCount = 0;
        if (response.evalCount() != null) {
            evalCount = response.evalCount();
        }
        long modelMs = 0;
        if (response.totalDuration() != null) {
            modelMs = Duration.ofNanos(response.totalDuration()).toMillis();
        }
        log.info("AI 호출 완료: model={}, promptEvalCount={}, evalCount={}, doneReason={}, elapsedMs={}, modelMs={}",
                properties.model(), promptEvalCount, evalCount, response.doneReason(), elapsed.toMillis(), modelMs);

        return new ChatResult(response.message().content(), response.doneReason(), promptEvalCount, evalCount, elapsed);
    }

    // 마감 초과, 읽을 수 없는 응답, 그 밖의 실패를 나눈다
    // 이전 구현은 원인 사슬 첫 칸(감싼 예외)에서 마감 경과를 먼저 봐서, 마감이 연결 마감(10초) 이하면
    // 연결 실패도 MODEL_TIMEOUT으로 나눠 회로 차단을 열었다(5단계 검수, Task 073)
    // private OllamaError classify(Throwable failure, Duration elapsed) {
    //     boolean deadlinePassed = elapsed.compareTo(properties.timeout()) >= 0;
    //     for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
    //         if (cause instanceof HttpConnectTimeoutException) {
    //             return OllamaError.MODEL_ERROR;
    //         }
    //         if (deadlinePassed || cause instanceof HttpTimeoutException) {
    //             return OllamaError.MODEL_TIMEOUT;
    //         }
    //         if (cause instanceof HttpMessageNotReadableException) {
    //             return OllamaError.MODEL_INVALID_OUTPUT;
    //         }
    //     }
    //     return deadlinePassed ? OllamaError.MODEL_TIMEOUT : OllamaError.MODEL_ERROR;
    // }
    OllamaError classify(Throwable failure, Duration elapsed) {
        // 1. 연결조차 못 했으면 추론이 돌지 않았으므로 경과 시간과 상관없이 시간 초과로 보지 않는다(회로 차단을 열지 않는다)
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpConnectTimeoutException) {
                return OllamaError.MODEL_ERROR;
            }
        }

        // 2. 답을 받는 도중에 마감이 지나면 시간 초과가 아닌 입출력·해석 예외로 올라오므로 경과 시간을 먼저 본다
        if (elapsed.compareTo(properties.timeout()) >= 0) {
            return OllamaError.MODEL_TIMEOUT;
        }

        // 3. 원인 사슬에서 응답 시간 초과와 읽을 수 없는 응답을 찾는다
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpTimeoutException) {
                return OllamaError.MODEL_TIMEOUT;
            }
            if (cause instanceof HttpMessageNotReadableException) {
                return OllamaError.MODEL_INVALID_OUTPUT;
            }
        }
        return OllamaError.MODEL_ERROR;
    }

    private Duration elapsedSince(long startedNanos) {
        return Duration.ofNanos(System.nanoTime() - startedNanos);
    }
}
