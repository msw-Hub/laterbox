package com.laterbox.infra.http;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import okhttp3.OkHttpClient;
import okio.Buffer;
import okio.BufferedSink;
import okio.GzipSink;
import okio.Okio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 응답 형식·크기·시간 제한(PRD 5.2 SSRF-09, 6.2 응답 크기, Task 044 확정 시나리오 48~53). HTML이 아닌 파일을 본문으로 처리하는 사고,
 * 압축 폭탄이나 거짓 Content-Length로 메모리를 채우는 사고, 느린 서버에 붙잡혀 작업이 멈추는 사고를 막는다.
 */
class SafeHttpClientResponseTest {

    private static final long LIMIT = 5L * 1024 * 1024; // 운영 한도 그대로 5MB
    private static final FetchProperties PROPERTIES = new FetchProperties(Duration.ofSeconds(10), 3, LIMIT);

    private MockWebServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = new MockWebServer();
        server.start(InetAddress.getByName(TestServerClassifier.SERVER_IP), 0);
    }

    @AfterEach
    void closeServer() {
        server.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/html; charset=utf-8", "TEXT/HTML", "application/xhtml+xml; charset=utf-8"})
    void HTML_형식은_대소문자와_문자_집합과_상관없이_받는다(String contentType) throws Exception {
        // given: 48
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", contentType).body("<p>본문</p>").build());

        // when
        FetchResult result = client(PROPERTIES).fetch("http://ok.test/");

        // then
        assertThat(text(result)).isEqualTo("<p>본문</p>");
    }

    @Test
    void 본문은_글자로_바꾸지_않고_받은_바이트와_헤더의_문자_집합을_그대로_넘긴다() throws Exception {
        // given: EUC-KR 페이지. 헤더에 문자 집합이 있는 응답과 없는 응답(옛 사이트는 meta 태그에만 적는 경우가 있다)
        byte[] eucKr = "<meta charset=\"euc-kr\"><p>한글</p>".getBytes(Charset.forName("EUC-KR"));
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html; charset=EUC-KR")
                .body(new Buffer().write(eucKr)).build());
        server.enqueue(html(new Buffer().write(eucKr)));
        SafeHttpClient client = client(PROPERTIES);

        // when
        FetchResult withHeader = client.fetch("http://ok.test/");
        FetchResult withoutHeader = client.fetch("http://ok.test/");

        // then: 바이트가 UTF-8로 바뀌며 깨지지 않고, 문자 집합 판단은 추출 단계(Jsoup)에 맡긴다
        assertThat(withHeader.body()).isEqualTo(eucKr);
        assertThat(withHeader.charset()).isEqualTo(Charset.forName("EUC-KR"));
        assertThat(withoutHeader.body()).isEqualTo(eucKr);
        assertThat(withoutHeader.charset()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/pdf", "image/png", "text/plain", "text/html-evil", "application/octet-stream", ""})
    void HTML이_아닌_형식은_UNSUPPORTED_CONTENT_TYPE이다(String contentType) {
        // given: 49. 빈 값은 형식 헤더가 없는 응답이다. 내용은 HTML이어도 형식으로만 판정한다
        MockResponse.Builder response = new MockResponse.Builder().body("<html><p>위장</p></html>");
        if (!contentType.isEmpty()) {
            response.setHeader("Content-Type", contentType);
        }
        server.enqueue(response.build());

        // when, then
        assertFetchFails(client(PROPERTIES), FetchError.UNSUPPORTED_CONTENT_TYPE);
    }

    @Test
    void 정확히_5MB는_받고_1바이트라도_넘으면_RESPONSE_TOO_LARGE다() throws Exception {
        // given: 50
        server.enqueue(html(new Buffer().write(new byte[(int) LIMIT])));
        server.enqueue(html(new Buffer().write(new byte[(int) LIMIT + 1])));
        SafeHttpClient client = client(PROPERTIES);

        // when
        FetchResult exact = client.fetch("http://ok.test/");

        // then
        assertThat(exact.body()).hasSize((int) LIMIT);
        assertFetchFails(client, FetchError.RESPONSE_TOO_LARGE);
    }

    @Test
    void 압축_폭탄은_푼_바이트가_5MB를_넘는_순간_끊는다() throws Exception {
        // given: 51. 0으로 채운 50MB를 gzip으로 압축하면 수십 KB다
        Buffer compressed = new Buffer();
        try (BufferedSink gzip = Okio.buffer(new GzipSink(compressed))) {
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 50; i++) {
                gzip.write(zeros);
            }
        }
        assertThat(compressed.size()).isLessThan(LIMIT / 10);
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html")
                .setHeader("Content-Encoding", "gzip").body(compressed).build());

        // when, then
        assertFetchFails(client(PROPERTIES), FetchError.RESPONSE_TOO_LARGE);
    }

    @Test
    void 길이를_알리지_않는_큰_응답도_읽은_바이트로_끊는다() {
        // given: 52. Content-Length 없이 청크로 6MB를 보낸다. 헤더가 아니라 실제로 읽은 양으로 판정해야 막힌다
        Buffer big = new Buffer().write(new byte[6 * 1024 * 1024]);
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").chunkedBody(big, 64 * 1024).build());

        // when, then
        assertFetchFails(client(PROPERTIES), FetchError.RESPONSE_TOO_LARGE);
    }

    @Test
    void 첫_바이트가_늦거나_본문이_아주_느리면_마감_시간에_끊는다() {
        // given: 53. 마감 1초. 첫 응답은 2초 늦게, 둘째는 1초에 1바이트씩
        FetchProperties shortDeadline = new FetchProperties(Duration.ofSeconds(1), 3, LIMIT);
        server.enqueue(html(new Buffer().writeUtf8("늦음")).newBuilder().headersDelay(2, TimeUnit.SECONDS).build());
        server.enqueue(html(new Buffer().writeUtf8("아주 느린 본문입니다")).newBuilder()
                .throttleBody(1, 1, TimeUnit.SECONDS).build());
        SafeHttpClient client = client(shortDeadline);

        // when
        long started = System.nanoTime();
        assertFetchFails(client, FetchError.NETWORK_ERROR);
        assertFetchFails(client, FetchError.NETWORK_ERROR);
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

        // then: 둘 다 마감(1초) 근처에서 끝난다
        assertThat(elapsedMillis).isLessThan(3500);
    }

    // HTML 형식 응답
    private static MockResponse html(Buffer body) {
        return new MockResponse.Builder().setHeader("Content-Type", "text/html").body(body).build();
    }

    // 실패 유형까지 확인한다
    private static void assertFetchFails(SafeHttpClient client, FetchError expected) {
        assertThatThrownBy(() -> client.fetch("http://ok.test/"))
                .isInstanceOfSatisfying(FetchException.class, e -> assertThat(e.getError()).isEqualTo(expected));
    }

    // 운영 빌더에 가짜 DNS와 포트를 돌리는 소켓만 끼운다(결정 D7)
    private SafeHttpClient client(FetchProperties properties) {
        TestServerClassifier testServer = new TestServerClassifier();
        FakeDns dns = new FakeDns(testServer).answer("ok.test", TestServerClassifier.SERVER_IP);
        TestSocketFactory sockets = new TestSocketFactory(testServer, server.getPort(), server.getPort());
        OkHttpClient okHttpClient = SafeHttpClientConfig.baseBuilder(dns, sockets).build();
        return new SafeHttpClient(okHttpClient, new AddressClassifier(), properties);
    }

    // 테스트 응답은 UTF-8로 보냈으므로 UTF-8로 읽어 비교한다
    private static String text(FetchResult result) {
        return new String(result.body(), StandardCharsets.UTF_8);
    }
}
