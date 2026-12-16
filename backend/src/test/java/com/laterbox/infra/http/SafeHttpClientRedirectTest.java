package com.laterbox.infra.http;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 수동 리다이렉트와 공유 마감(PRD 5.2 SSRF-03·08, Task 044 확정 시나리오 38~47). 공개 주소가 내부 주소로 리다이렉트해 서버가
 * 내부망에 연결되는 사고, 리다이렉트를 끝없이 따라가거나 느린 서버에 붙잡혀 작업이 멈추는 사고를 막는다.
 * 클라이언트는 운영 빌더 그대로이고, DNS 조회 함수와 연결 포트만 바꾼다(결정 D7). 주소 검사의 분류기는 운영 그대로다.
 */
class SafeHttpClientRedirectTest {

    private static final FetchProperties PROPERTIES = new FetchProperties(Duration.ofSeconds(10), 3, 5 * 1024 * 1024);

    private MockWebServer server;
    private MockWebServer httpsServer;
    private TestSocketFactory sockets;

    @BeforeEach
    void startServer() throws IOException {
        server = new MockWebServer();
        server.start(InetAddress.getByName(TestServerClassifier.SERVER_IP), 0);
    }

    @AfterEach
    void closeServers() {
        server.close();
        if (httpsServer != null) {
            httpsServer.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // 39. 내부 주소 직접 표기와 localhost
            "http://127.0.0.1/", "http://10.0.0.1/", "http://localhost/", "http://[::1]/", "http://2130706433/", // secret-scan:allow 예시 주소
            // 40. Location 변형(HttpUrl이 실제로 푸는 대로 검사한다)
            "//127.0.0.1/", "\\\\127.0.0.1/", "/\\127.0.0.1/", "http://127。0。0。1/", "http://127.0.0.1./",
            // 42. 내부 주소가 섞인 DNS 응답
            "http://mixed.test/"
    })
    void 내부_주소로_가는_리다이렉트는_SSRF_BLOCKED이고_연결하지_않는다(String location) {
        // given
        server.enqueue(redirect(302, location));
        SafeHttpClient client = client(PROPERTIES);

        // when, then: 처음 요청 하나만 연결하고 리다이렉트 대상에는 연결하지 않는다
        assertFetchFails(client, "http://ok.test/", FetchError.SSRF_BLOCKED);
        assertThat(sockets.connected).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 303, 307, 308})
    void 리다이렉트_코드_종류와_상관없이_내부_주소는_막는다(int code) {
        // given: 43
        server.enqueue(redirect(code, "http://127.0.0.1/"));

        // when, then
        assertFetchFails(client(PROPERTIES), "http://ok.test/", FetchError.SSRF_BLOCKED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://ok.test/", "http://ok.test:8080/", "https://ok.test:80/", "http://user@ok.test/",
            "http://@ok.test/", "http://user:pass@ok.test/", "/\\@ok.test/", "\\/@ok.test/", "http:/\\@ok.test/",
            "http:///@ok.test/"})
    void 형식을_어긴_리다이렉트는_INVALID_URL이다(String location) {
        // given: 41
        server.enqueue(redirect(302, location));

        // when, then
        assertFetchFails(client(PROPERTIES), "http://ok.test/", FetchError.INVALID_URL);
    }

    @Test
    void 첫_주소의_빈_사용자_정보도_INVALID_URL이고_쿼리_안의_주소는_사용자_정보로_보지_않는다() throws Exception {
        // given: 41. 쿼리 안의 //…@는 정상 상대 경로다
        server.enqueue(redirect(302, "/login?next=https://user@example.com/"));
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").body("로그인").build());
        SafeHttpClient client = client(PROPERTIES);

        // when, then
        assertFetchFails(client, "http://@ok.test/", FetchError.INVALID_URL);
        assertThat(text(client.fetch("http://ok.test/"))).isEqualTo("로그인");
    }

    @ParameterizedTest
    @CsvSource({"404, HTTP_4XX", "304, HTTP_4XX", "408, HTTP_408", "500, HTTP_5XX", "503, HTTP_5XX"})
    void 성공이_아닌_상태_코드는_PRD_4_6의_실패_유형으로_바꾼다(int code, FetchError expected) {
        // given: 재시도 대상(408·5xx)과 즉시 실패(4xx, 리다이렉트가 아닌 3xx, N9)를 구분한다
        server.enqueue(new MockResponse.Builder().code(code).build());

        // when, then
        assertFetchFails(client(PROPERTIES), "http://ok.test/", expected);
    }

    @Test
    void 응답_429는_Retry_After_값을_함께_넘긴다() {
        // given
        server.enqueue(new MockResponse.Builder().code(429).setHeader("Retry-After", "120").build());

        // when, then
        assertThatThrownBy(() -> client(PROPERTIES).fetch("http://ok.test/"))
                .isInstanceOfSatisfying(FetchException.class, e -> {
                    assertThat(e.getError()).isEqualTo(FetchError.HTTP_429);
                    assertThat(e.getRetryAfter()).isEqualTo("120");
                });
    }

    @Test
    void Location이_없는_리다이렉트는_INVALID_URL이다() {
        // given: 45
        server.enqueue(new MockResponse.Builder().code(302).build());

        // when, then
        assertFetchFails(client(PROPERTIES), "http://ok.test/", FetchError.INVALID_URL);
    }

    @Test
    void 상대_경로_리다이렉트는_같은_호스트로_다시_검사하고_따라간다() throws Exception {
        // given: 44
        server.enqueue(redirect(302, "/next"));
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").body("<p>다음</p>").build());

        // when
        FetchResult result = client(PROPERTIES).fetch("http://ok.test/");

        // then
        assertThat(result.finalUrl()).isEqualTo("http://ok.test/next");
        assertThat(text(result)).isEqualTo("<p>다음</p>");
        assertThat(sockets.connected).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({"3, true", "4, false"})
    void 리다이렉트는_3번까지_따라가고_4번째는_INVALID_URL이다(int redirectCount, boolean succeeds) throws Exception {
        // given: 46
        for (int i = 1; i <= redirectCount; i++) {
            server.enqueue(redirect(302, "/step" + i));
        }
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").body("끝").build());
        SafeHttpClient client = client(PROPERTIES);

        // when, then
        if (succeeds) {
            assertThat(text(client.fetch("http://ok.test/"))).isEqualTo("끝");
        } else {
            assertFetchFails(client, "http://ok.test/", FetchError.INVALID_URL);
            assertThat(server.getRequestCount()).isEqualTo(4);
        }
    }

    @Test
    void 단계마다_늦게_답하는_리다이렉트는_공유_마감_시간에_끊긴다() {
        // given: 47. 마감 1초, 단계마다 0.4초 지연 리다이렉트 3번이면 마지막 단계 도중 마감이 지난다
        FetchProperties shortDeadline = new FetchProperties(Duration.ofSeconds(1), 3, 5 * 1024 * 1024);
        for (int i = 1; i <= 3; i++) {
            server.enqueue(redirect(302, "/slow" + i).newBuilder().headersDelay(400, TimeUnit.MILLISECONDS).build());
        }
        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").headersDelay(400, TimeUnit.MILLISECONDS).body("늦음").build());
        SafeHttpClient client = client(shortDeadline);

        // when
        long started = System.nanoTime();
        assertFetchFails(client, "http://ok.test/", FetchError.NETWORK_ERROR);
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

        // then: 단계마다 새로 재는 방식이었다면 끝까지 갔을 것이다
        assertThat(elapsedMillis).isLessThan(1500);
    }

    @Test
    void HTTP에서_HTTPS로_가는_리다이렉트도_같은_검사를_거친다() throws Exception {
        // given: 38. http://ok.test → https://ok.test/page(성공), https://127.0.0.1/(차단)
        TestCertificates certificates = TestCertificates.forHost("ok.test");
        httpsServer = new MockWebServer();
        httpsServer.useHttps(certificates.serverContext.getSocketFactory());
        httpsServer.start(InetAddress.getByName(TestServerClassifier.SERVER_IP), 0);
        server.enqueue(redirect(302, "https://ok.test/page"));
        httpsServer.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html").body("보안").build());
        server.enqueue(redirect(302, "https://127.0.0.1/"));
        SafeHttpClient client = client(PROPERTIES, certificates);

        // when
        FetchResult result = client.fetch("http://ok.test/");

        // then
        assertThat(result.finalUrl()).isEqualTo("https://ok.test/page");
        assertThat(text(result)).isEqualTo("보안");
        assertFetchFails(client, "http://ok.test/", FetchError.SSRF_BLOCKED);
    }

    // 리다이렉트 응답. 전각 점 같은 ASCII 밖 글자도 그대로 보내려고 느슨한 헤더로 넣는다
    private static MockResponse redirect(int code, String location) {
        return new MockResponse.Builder().code(code).addHeaderLenient("Location", location).build();
    }

    // 실패 유형까지 확인한다
    private static void assertFetchFails(SafeHttpClient client, String url, FetchError expected) {
        assertThatThrownBy(() -> client.fetch(url))
                .isInstanceOfSatisfying(FetchException.class, e -> assertThat(e.getError()).isEqualTo(expected));
    }

    private SafeHttpClient client(FetchProperties properties) {
        return client(properties, null);
    }

    // 운영 빌더에 가짜 DNS와 포트를 돌리는 소켓만 끼운다. 주소 검사의 분류기는 운영 그대로다
    private SafeHttpClient client(FetchProperties properties, TestCertificates certificates) {
        TestServerClassifier testServer = new TestServerClassifier();
        FakeDns dns = new FakeDns(testServer)
                .answer("ok.test", TestServerClassifier.SERVER_IP)
                .answer("mixed.test", "8.8.8.8", "10.0.0.5"); // secret-scan:allow 예시 주소
        int httpsPort = server.getPort();
        if (httpsServer != null) {
            httpsPort = httpsServer.getPort();
        }
        sockets = new TestSocketFactory(testServer, server.getPort(), httpsPort);
        OkHttpClient.Builder builder = SafeHttpClientConfig.baseBuilder(dns, sockets);
        if (certificates != null) {
            builder.sslSocketFactory(certificates.clientContext.getSocketFactory(), certificates.clientTrustManager);
        }
        return new SafeHttpClient(builder.build(), new AddressClassifier(), properties);
    }

    // 테스트 응답은 UTF-8로 보냈으므로 UTF-8로 읽어 비교한다
    private static String text(FetchResult result) {
        return new String(result.body(), StandardCharsets.UTF_8);
    }
}
