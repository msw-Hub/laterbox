package com.laterbox.infra.http;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 수집용 OkHttp 클라이언트 설정(PRD 5.2 SSRF-07·11, Task 044 확정 시나리오 31~35). 앞 요청의 연결을 다시 써서 검사를 건너뛰는 사고,
 * JVM 프록시를 타서 연결 직전 검사가 프록시 주소만 보는 사고, 차단된 뒤 다른 주소로 다시 붙는 사고를 막는다.
 * 클라이언트는 운영 빌더({@link SafeHttpClientConfig#baseBuilder}) 그대로이고, DNS 조회 함수와 연결 포트만 바꾼다(결정 D7).
 */
class SafeHttpClientConfigTest {

    private static final String UNUSED_IP = "127.0.0.3"; // 아무 서버도 듣지 않는 주소(연결 거부 흉내)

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

    @Test
    void 같은_호스트에_두_번_요청해도_연결과_DNS_조회를_매번_새로_한다() throws Exception {
        // given: 33. HTTP/1.1, Connection: close
        server.enqueue(new MockResponse.Builder().body("첫째").build());
        server.enqueue(new MockResponse.Builder().body("둘째").build());
        TestServerClassifier classifier = new TestServerClassifier();
        FakeDns dns = new FakeDns(classifier).answer("ok.test", TestServerClassifier.SERVER_IP);
        TestSocketFactory sockets = new TestSocketFactory(classifier, server.getPort(), server.getPort());
        OkHttpClient client = SafeHttpClientConfig.baseBuilder(dns, sockets).build();

        // when
        Protocol firstProtocol = protocolOf(client, "http://ok.test/a");
        Protocol secondProtocol = protocolOf(client, "http://ok.test/b");

        // then
        assertThat(firstProtocol).isEqualTo(Protocol.HTTP_1_1);
        assertThat(secondProtocol).isEqualTo(Protocol.HTTP_1_1);
        assertThat(sockets.connected).hasSize(2);
        assertThat(dns.asked).containsExactly("ok.test", "ok.test");
        RecordedRequest first = server.takeRequest(5, TimeUnit.SECONDS);
        assertThat(first.getHeaders().get("Connection")).isEqualTo("close");
    }

    @Test
    void JVM_기본_프록시가_있어도_프록시를_타지_않는다() throws Exception {
        // given: 34. 프록시를 타면 아무도 듣지 않는 주소로 가서 실패한다
        server.enqueue(new MockResponse.Builder().body("직접").build());
        TestServerClassifier classifier = new TestServerClassifier();
        FakeDns dns = new FakeDns(classifier).answer("ok.test", TestServerClassifier.SERVER_IP);
        TestSocketFactory sockets = new TestSocketFactory(classifier, server.getPort(), server.getPort());
        // OkHttp는 build() 때 JVM 기본 프록시 설정을 읽어 고정하므로, 클라이언트를 만들기 전에 바꿔 둔다
        ProxySelector original = ProxySelector.getDefault();
        ProxySelector.setDefault(new FixedProxySelector(new InetSocketAddress(UNUSED_IP, 8080)));

        // when
        String body;
        try {
            OkHttpClient client = SafeHttpClientConfig.baseBuilder(dns, sockets).build();
            body = bodyOf(client, "http://ok.test/");
        } finally {
            ProxySelector.setDefault(original);
        }

        // then: 서버에 직접 연결했고, 요청 줄도 프록시용 전체 주소가 아니다
        assertThat(body).isEqualTo("직접");
        assertThat(server.takeRequest(5, TimeUnit.SECONDS).getTarget()).isEqualTo("/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1/", "http://localhost/", "http://[::1]/", "http://127.0.0.1:8080/",
            "http://10.0.0.5/"}) // secret-scan:allow 예시 주소
    void 운영_설정_그대로의_클라이언트는_내부_주소에_연결하지_않는다(String url) {
        // given: 35. 가짜 DNS도 테스트 예외도 없는 운영 구성(결정 D7 조건 3)
        AddressClassifier classifier = new AddressClassifier();
        OkHttpClient client = SafeHttpClientConfig.baseBuilder(new SafeDns(classifier), new SafeSocketFactory(classifier))
                .callTimeout(5, TimeUnit.SECONDS).build();

        // when, then
        assertThatThrownBy(() -> bodyOf(client, url)).isInstanceOf(SsrfBlockedException.class);
    }

    @Test
    void 연결_직전_검사에_막히면_다음_주소로_다시_붙지_않는다() {
        // given: 31. DNS 겹을 일부러 통과시키고(모두 허용), 소켓 겹에서 첫 주소 127.0.0.1이 막히게 한다
        AddressClassifier allowAll = new AllowAllClassifier();
        FakeDns dns = new FakeDns(allowAll).answer("ok.test", "127.0.0.1", TestServerClassifier.SERVER_IP);
        TestSocketFactory sockets = new TestSocketFactory(new TestServerClassifier(), server.getPort(), server.getPort());
        OkHttpClient client = SafeHttpClientConfig.baseBuilder(dns, sockets).build();

        // when, then: 결정 D5
        assertThatThrownBy(() -> bodyOf(client, "http://ok.test/")).isInstanceOf(SsrfBlockedException.class);
        assertThat(sockets.attempts).hasSize(1);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void 첫_주소가_연결을_거부하면_다른_주소로_다시_붙지_않고_실패한다() {
        // given: 32. 첫 주소는 아무도 듣지 않고, 둘째 주소에는 정상 서버가 있다
        server.enqueue(new MockResponse.Builder().body("둘째 주소").build());
        TestServerClassifier classifier = new TestServerClassifier(UNUSED_IP);
        FakeDns dns = new FakeDns(classifier).answer("ok.test", UNUSED_IP, TestServerClassifier.SERVER_IP);
        TestSocketFactory sockets = new TestSocketFactory(classifier, server.getPort(), server.getPort());
        OkHttpClient client = SafeHttpClientConfig.baseBuilder(dns, sockets).callTimeout(10, TimeUnit.SECONDS).build();

        // when, then: 결정 D5. 재시도 없이 연결 실패(NETWORK_ERROR 대상)
        assertThatThrownBy(() -> bodyOf(client, "http://ok.test/")).isInstanceOf(ConnectException.class);
        assertThat(sockets.attempts).hasSize(1);
        assertThat(server.getRequestCount()).isZero();
    }

    // GET 요청의 본문
    private static String bodyOf(OkHttpClient client, String url) throws IOException {
        try (Response response = client.newCall(new Request.Builder().url(url).build()).execute()) {
            return response.body().string();
        }
    }

    // GET 요청의 프로토콜
    private static Protocol protocolOf(OkHttpClient client, String url) throws IOException {
        try (Response response = client.newCall(new Request.Builder().url(url).build()).execute()) {
            response.body().string();
            return response.protocol();
        }
    }

    /** 모든 주소를 허용하는 분류기. 소켓 겹 하나만 따로 시험할 때 DNS 겹을 통과시키는 데만 쓴다. */
    private static class AllowAllClassifier extends AddressClassifier {
        @Override
        public boolean isBlocked(byte[] address) {
            return false;
        }
    }

    /** 늘 같은 HTTP 프록시를 고르는 JVM 프록시 설정. */
    private static class FixedProxySelector extends ProxySelector {

        private final SocketAddress proxyAddress;

        FixedProxySelector(SocketAddress proxyAddress) {
            this.proxyAddress = proxyAddress;
        }

        @Override
        public List<Proxy> select(URI uri) {
            return List.of(new Proxy(Proxy.Type.HTTP, proxyAddress));
        }

        @Override
        public void connectFailed(URI uri, SocketAddress address, IOException e) {
        }
    }
}
