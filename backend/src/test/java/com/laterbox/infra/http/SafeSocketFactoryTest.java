package com.laterbox.infra.http;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.net.ssl.SSLPeerUnverifiedException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 연결 직전 검사(PRD 5.2 SSRF-05·06, Task 044 확정 시나리오 28~30, 36~37). 앞 겹을 건너뛴 주소로 TCP 연결이 열리는 사고,
 * HTTPS 연결이 이 검사를 거치지 않는 사고, 인증서 호스트 검증이 꺼지는 사고를 막는다.
 */
class SafeSocketFactoryTest {

    private final SafeSocketFactory productionFactory = new SafeSocketFactory(new AddressClassifier());
    private MockWebServer httpServer;
    private MockWebServer httpsServer;

    @AfterEach
    void closeServers() {
        if (httpServer != null) {
            httpServer.close();
        }
        if (httpsServer != null) {
            httpsServer.close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1:80", "10.0.0.5:443", "[::1]:80", "8.8.8.8:8080", "8.8.8.8:22"}) // secret-scan:allow 예시 주소
    void 차단_대역이나_허용하지_않는_포트는_connect_두_가지_모두_거부한다(String target) throws Exception {
        // given: 28. 운영 분류기
        int colon = target.lastIndexOf(':');
        String host = target.substring(0, colon).replace("[", "").replace("]", "");
        InetSocketAddress endpoint = new InetSocketAddress(InetAddress.getByName(host), Integer.parseInt(target.substring(colon + 1)));

        // when, then: 타임아웃 없는 connect와 있는 connect
        try (Socket first = productionFactory.createSocket(); Socket second = productionFactory.createSocket()) {
            assertThatThrownBy(() -> first.connect(endpoint)).isInstanceOf(SsrfBlockedException.class);
            assertThatThrownBy(() -> second.connect(endpoint, 1000)).isInstanceOf(SsrfBlockedException.class);
            assertThat(first.isConnected()).isFalse();
            assertThat(second.isConnected()).isFalse();
        }
    }

    @Test
    void IP로_바뀌지_않은_주소는_연결하지_않는다() throws Exception {
        // given: 29. 이름 그대로 연결하면 운영체제가 검사 없이 DNS를 묻는다
        InetSocketAddress unresolved = InetSocketAddress.createUnresolved("ok.test", 443);

        // when, then
        try (Socket socket = productionFactory.createSocket()) {
            assertThatThrownBy(() -> socket.connect(unresolved, 1000)).isInstanceOf(SsrfBlockedException.class);
        }
        assertThatThrownBy(() -> productionFactory.createSocket("ok.test", 443)).isInstanceOf(SsrfBlockedException.class);
    }

    @Test
    void HTTP와_HTTPS_모두_검사를_거쳐_연결하고_HTTPS는_원래_호스트_이름으로_인증서를_검증한다() throws Exception {
        // given: 30, 36. ok.test → 테스트 서버, 인증서도 ok.test
        TestCertificates certificates = TestCertificates.forHost("ok.test");
        startServers(certificates);
        httpServer.enqueue(new MockResponse.Builder().body("http").build());
        httpsServer.enqueue(new MockResponse.Builder().body("https").build());
        TestServerClassifier classifier = new TestServerClassifier();
        TestSocketFactory sockets = new TestSocketFactory(classifier, httpServer.getPort(), httpsServer.getPort());
        OkHttpClient client = client(classifier, sockets, certificates);

        // when
        String httpBody = get(client, "http://ok.test/");
        String httpsBody = get(client, "https://ok.test/");

        // then: 두 연결 모두 우리 팩토리의 검사를 지났고, HTTPS는 SNI에 원래 이름을 실었다
        assertThat(httpBody).isEqualTo("http");
        assertThat(httpsBody).isEqualTo("https");
        assertThat(sockets.connected).hasSize(2);
        assertThat(sockets.connected.get(0).getPort()).isEqualTo(80);
        assertThat(sockets.connected.get(1).getPort()).isEqualTo(443);
        RecordedRequest httpsRequest = httpsServer.takeRequest(5, TimeUnit.SECONDS);
        assertThat(httpsRequest.getHandshakeServerNames()).containsExactly("ok.test");
    }

    @Test
    void 인증서_호스트_이름이_다르면_HTTPS_연결을_거부한다() throws Exception {
        // given: 37. ok.test에 연결했는데 서버 인증서는 other.test
        TestCertificates otherCertificate = TestCertificates.forHost("other.test");
        startServers(otherCertificate);
        httpsServer.enqueue(new MockResponse.Builder().body("가짜").build());
        TestServerClassifier classifier = new TestServerClassifier();
        TestSocketFactory sockets = new TestSocketFactory(classifier, httpServer.getPort(), httpsServer.getPort());
        OkHttpClient client = client(classifier, sockets, otherCertificate);

        // when, then
        assertThatThrownBy(() -> get(client, "https://ok.test/")).isInstanceOf(SSLPeerUnverifiedException.class);
    }

    // 테스트 서버 둘(HTTP, HTTPS)을 127.0.0.2에 띄운다
    private void startServers(TestCertificates certificates) throws Exception {
        InetAddress serverIp = InetAddress.getByName(TestServerClassifier.SERVER_IP);
        httpServer = new MockWebServer();
        httpServer.start(serverIp, 0);
        httpsServer = new MockWebServer();
        httpsServer.useHttps(certificates.serverContext.getSocketFactory());
        httpsServer.start(serverIp, 0);
    }

    // 049의 운영 클라이언트 설정 전, 이 Task의 겹만 연결한 클라이언트
    private static OkHttpClient client(AddressClassifier classifier, TestSocketFactory sockets, TestCertificates certificates) {
        FakeDns dns = new FakeDns(classifier).answer("ok.test", TestServerClassifier.SERVER_IP);
        return new OkHttpClient.Builder()
                .dns(dns)
                .socketFactory(sockets)
                .sslSocketFactory(certificates.clientContext.getSocketFactory(), certificates.clientTrustManager)
                .retryOnConnectionFailure(false)
                .callTimeout(10, TimeUnit.SECONDS)
                .build();
    }

    // GET 요청을 보내고 본문을 돌려준다
    private static String get(OkHttpClient client, String url) throws Exception {
        try (Response response = client.newCall(new Request.Builder().url(url).build()).execute()) {
            return response.body().string();
        }
    }
}
