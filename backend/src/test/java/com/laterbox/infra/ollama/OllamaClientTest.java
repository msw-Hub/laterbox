package com.laterbox.infra.ollama;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.net.http.HttpConnectTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 가짜 Ollama 서버로 요청 모양, 응답 해석, 실패 분류를 확인한다(Task 065).
 * 실패 분류가 틀리면 연결 실패가 회로 차단을 열거나, 시간 초과가 회로 차단을 열지 못한다(PRD 4.5).
 */
class OllamaClientTest {

    private static final String ANSWER = """
            {"model":"test-model","message":{"role":"assistant","content":"{\\"lines\\":[]}"},"done":true,
             "done_reason":"stop","total_duration":2000000000,"prompt_eval_count":1912,"eval_count":105}
            """;

    private final MockWebServer server = new MockWebServer();

    @BeforeEach
    void start() throws IOException {
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void stream과_think를_끄고_답_모양과_토큰_상한을_담아_api_chat을_부른다() throws InterruptedException {
        // given
        server.enqueue(json(200, ANSWER).build());

        // when
        client(Duration.ofSeconds(5)).chat(messages(), SummarySchema.SCHEMA);

        // then
        RecordedRequest request = server.takeRequest();
        assertThat(request.getTarget()).isEqualTo("/api/chat");
        assertThat(request.getBody().utf8())
                .contains("\"model\":\"test-model\"", "\"stream\":false", "\"think\":false")
                .contains("\"num_ctx\":8192", "\"num_predict\":512", "\"temperature\":0.2")
                .contains("\"format\":{", "\"keywords\"", "\"role\":\"system\"");
    }

    @Test
    void 답_글자와_토큰_수를_읽는다() {
        // given
        server.enqueue(json(200, ANSWER).build());

        // when
        ChatResult result = client(Duration.ofSeconds(5)).chat(messages(), SummarySchema.SCHEMA);

        // then
        assertThat(result.content()).isEqualTo("{\"lines\":[]}");
        assertThat(result.doneReason()).isEqualTo("stop");
        assertThat(result.promptEvalCount()).isEqualTo(1912);
        assertThat(result.evalCount()).isEqualTo(105);
    }

    @Test
    void 응답이_시작되지_않은_채_마감이_지나면_MODEL_TIMEOUT이다() {
        // given
        server.enqueue(json(200, ANSWER).headersDelay(3, TimeUnit.SECONDS).build());

        // when, then
        assertFails(client(Duration.ofMillis(300)), OllamaError.MODEL_TIMEOUT);
    }

    @Test
    void 응답_도중에_멈춰도_마감이_지나면_MODEL_TIMEOUT이다() {
        // given
        server.enqueue(json(200, ANSWER).bodyDelay(3, TimeUnit.SECONDS).build());

        // when, then
        assertFails(client(Duration.ofMillis(300)), OllamaError.MODEL_TIMEOUT);
    }

    @Test
    void 오류_상태_코드와_연결_실패는_MODEL_ERROR다() {
        // given
        server.enqueue(json(500, "{\"error\":\"model not loaded\"}").build());
        OllamaClient client = client(Duration.ofSeconds(5));

        // when, then
        assertFails(client, OllamaError.MODEL_ERROR);
        server.close();
        assertFails(client, OllamaError.MODEL_ERROR);
    }

    // 5단계 검수(Task 073): 이전 분류는 마감이 지났으면 원인을 보기 전에 MODEL_TIMEOUT으로 나눠,
    // 마감을 연결 마감(10초) 이하로 줄인 설정에서 연결 실패가 회로 차단을 열었다
    @Test
    void 연결_마감_초과는_전체_마감이_지났어도_MODEL_ERROR다() {
        // given: RestClient가 연결 마감 초과를 감싸 던지는 모양, 경과 시간은 전체 마감 이상
        OllamaClient client = client(Duration.ofMillis(300));
        RuntimeException failure = new ResourceAccessException("연결 실패", new HttpConnectTimeoutException("연결 마감"));

        // when
        OllamaError error = client.classify(failure, Duration.ofSeconds(10));

        // then
        assertThat(error).isEqualTo(OllamaError.MODEL_ERROR);
    }

    @Test
    void 읽을_수_없는_응답과_빈_답은_MODEL_INVALID_OUTPUT이다() {
        // given
        OllamaClient client = client(Duration.ofSeconds(5));
        server.enqueue(json(200, "{\"message\":").build());
        server.enqueue(json(200, "{\"message\":{\"role\":\"assistant\",\"content\":\"\"},\"done\":true}").build());

        // when, then
        assertFails(client, OllamaError.MODEL_INVALID_OUTPUT);
        assertFails(client, OllamaError.MODEL_INVALID_OUTPUT);
    }

    // 마감 0은 JDK HTTP 클라이언트에서 무제한이라 AI가 멈추면 작업이 영영 끝나지 않는다
    @Test
    void 마감이_0_이하이거나_요약_점유_시간_이상이거나_입력_글자_수가_0이면_설정을_만들_수_없다() {
        // when, then
        assertThatThrownBy(() -> properties(Duration.ZERO, 4000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(Duration.ofSeconds(-1), 4000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(Duration.ofMinutes(30), 4000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(null, 4000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties(Duration.ofMinutes(20), 0)).isInstanceOf(IllegalArgumentException.class);
    }

    private OllamaClient client(Duration timeout) {
        return new OllamaClient(properties(timeout, 4000));
    }

    private OllamaProperties properties(Duration timeout, int maxInputChars) {
        String baseUrl = "http://" + server.getHostName() + ":" + server.getPort();
        return new OllamaProperties(baseUrl, "test-model", timeout, 8192, 512, maxInputChars, 0.2);
    }

    private static List<ChatMessage> messages() {
        return List.of(new ChatMessage("system", "요약하라"), new ChatMessage("user", "본문"));
    }

    private static MockResponse.Builder json(int code, String body) {
        return new MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body);
    }

    private static void assertFails(OllamaClient client, OllamaError expected) {
        assertThatThrownBy(() -> client.chat(messages(), SummarySchema.SCHEMA))
                .isInstanceOfSatisfying(OllamaException.class,
                        e -> assertThat(e.getError()).isEqualTo(expected));
    }
}
