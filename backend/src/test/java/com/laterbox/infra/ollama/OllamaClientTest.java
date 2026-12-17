package com.laterbox.infra.ollama;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 가짜 Ollama 서버로 요청 모양, 응답 해석, 실패 분류를 확인한다(Task 065). */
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
    @DisplayName("stream·think를 끄고 답 모양과 토큰 상한을 담아 /api/chat을 부른다")
    void sendsChatRequest() throws InterruptedException {
        server.enqueue(json(200, ANSWER).build());

        client(Duration.ofSeconds(5)).chat(messages(), SummarySchema.SCHEMA);

        RecordedRequest request = server.takeRequest();
        assertThat(request.getTarget()).isEqualTo("/api/chat");
        assertThat(request.getBody().utf8())
                .contains("\"model\":\"test-model\"", "\"stream\":false", "\"think\":false")
                .contains("\"num_ctx\":8192", "\"num_predict\":512", "\"temperature\":0.2")
                .contains("\"format\":{", "\"keywords\"", "\"role\":\"system\"");
    }

    @Test
    @DisplayName("답 글자와 토큰 수를 읽는다")
    void readsAnswerAndTokenCounts() {
        server.enqueue(json(200, ANSWER).build());

        ChatResult result = client(Duration.ofSeconds(5)).chat(messages(), SummarySchema.SCHEMA);

        assertThat(result.content()).isEqualTo("{\"lines\":[]}");
        assertThat(result.doneReason()).isEqualTo("stop");
        assertThat(result.promptEvalCount()).isEqualTo(1912);
        assertThat(result.evalCount()).isEqualTo(105);
    }

    @Test
    @DisplayName("응답이 시작되지 않은 채 마감이 지나면 MODEL_TIMEOUT이다")
    void timesOutBeforeHeaders() {
        server.enqueue(json(200, ANSWER).headersDelay(3, TimeUnit.SECONDS).build());

        assertFails(client(Duration.ofMillis(300)), OllamaError.MODEL_TIMEOUT);
    }

    @Test
    @DisplayName("응답 도중에 멈춰도 마감이 지나면 MODEL_TIMEOUT이다")
    void timesOutWhileReadingBody() {
        server.enqueue(json(200, ANSWER).bodyDelay(3, TimeUnit.SECONDS).build());

        assertFails(client(Duration.ofMillis(300)), OllamaError.MODEL_TIMEOUT);
    }

    @Test
    @DisplayName("오류 상태 코드와 연결 실패는 MODEL_ERROR다")
    void mapsServerErrorAndConnectionFailure() {
        server.enqueue(json(500, "{\"error\":\"model not loaded\"}").build());
        OllamaClient client = client(Duration.ofSeconds(5));

        assertFails(client, OllamaError.MODEL_ERROR);

        server.close();
        assertFails(client, OllamaError.MODEL_ERROR);
    }

    @Test
    @DisplayName("읽을 수 없는 응답과 빈 답은 MODEL_INVALID_OUTPUT이다")
    void mapsUnreadableAndEmptyAnswer() {
        OllamaClient client = client(Duration.ofSeconds(5));
        server.enqueue(json(200, "{\"message\":").build());
        server.enqueue(json(200, "{\"message\":{\"role\":\"assistant\",\"content\":\"\"},\"done\":true}").build());

        assertFails(client, OllamaError.MODEL_INVALID_OUTPUT);
        assertFails(client, OllamaError.MODEL_INVALID_OUTPUT);
    }

    private OllamaClient client(Duration timeout) {
        String baseUrl = "http://" + server.getHostName() + ":" + server.getPort();
        return new OllamaClient(new OllamaProperties(baseUrl, "test-model", timeout, 8192, 512, 4000, 0.2));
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
