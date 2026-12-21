package com.laterbox.infra.http;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import okhttp3.OkHttpClient;
import okio.Buffer;
import okio.BufferedSink;
import okio.GzipSink;
import okio.Okio;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 3단계 기준 증명(PRD 5.2 검증 시나리오, 1.4(1), SSRF-11, Task 052). ROADMAP Task 052의 항목마다 대표 시나리오를 SafeHttpClient 전체
 * 흐름으로 돌리고, 결과와 실제 연결 IP(또는 연결 시도 없음)를 {@code build/ssrf-scenario-report.md}로 남긴다(DEVLOG 초안의 근거).
 * 대역·표기·리다이렉트 변형의 모든 경우는 단위 테스트(AddressClassifierTest 등)가 보고, 여기서는 겹이 이어져 동작하는지만 본다.
 */
@ExtendWith(OutputCaptureExtension.class)
class SsrfScenarioReportTest {

    private static final FetchProperties PROPERTIES = new FetchProperties(Duration.ofSeconds(10), 3, 5L * 1024 * 1024);
    private static final List<String> REPORT = new ArrayList<>(); // 보고서 표의 줄

    private MockWebServer server;
    private FakeDns dns;                 // 성공 흐름용: 테스트 서버 주소를 허용
    private TestSocketFactory sockets;
    private FakeDns blockingDns;         // 차단 흐름용: 운영 분류기 그대로(D7 조건 4)
    private TestSocketFactory blockingSockets;

    @BeforeEach
    void startServer() throws IOException {
        server = new MockWebServer();
        server.start(InetAddress.getByName(TestServerClassifier.SERVER_IP), 0);
        TestServerClassifier classifier = new TestServerClassifier();
        dns = new FakeDns(classifier)
                .answer("ok.test", TestServerClassifier.SERVER_IP)
                .answer("dual.test", TestServerClassifier.SERVER_IP, "2606:4700::1111")
                .answerThen("rebind.test", TestServerClassifier.SERVER_IP, "127.0.0.1");
        sockets = new TestSocketFactory(classifier, server.getPort(), server.getPort());
        AddressClassifier production = new AddressClassifier();
        blockingDns = new FakeDns(production).answer("mixed.test", "8.8.8.8", "10.0.0.5"); // secret-scan:allow 예시 주소
        blockingSockets = new TestSocketFactory(production, server.getPort(), server.getPort());
    }

    @AfterEach
    void closeServer() {
        server.close();
    }

    @AfterAll
    static void writeReport() throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("| 시나리오 | 요청 | 결과 | DNS 조회 | 연결 시도(IP:포트) |");
        lines.add("|---|---|---|---|---|");
        lines.addAll(REPORT);
        Path out = Path.of("build", "ssrf-scenario-report.md");
        Files.createDirectories(out.getParent());
        Files.write(out, lines, StandardCharsets.UTF_8);
    }

    @Test
    void 내부_주소_직접_표기는_연결_시도_없이_막힌다() {
        // 사설 IP, localhost, IPv6 루프백, 10진수·8진수 IP 표기
        String[] urls = {"http://10.0.0.5/", "http://localhost/", "http://[::1]/", "http://2130706433/", "http://0177.0.0.1/"}; // secret-scan:allow
        for (String url : urls) {
            String result = runBlocked("내부 주소 직접 표기", url);
            assertThat(result).isEqualTo("SSRF_BLOCKED");
        }
        assertThat(blockingSockets.attempts).isEmpty();
        assertThat(blockingDns.asked).isEmpty();
    }

    @Test
    void 허용되는_IP_직접_표기는_DNS를_묻지_않고_그_IP로만_연결한다() {
        // IP 직접 표기 요청(테스트 서버 주소를 공인 주소로 보고)
        server.enqueue(html("직접"));
        String result = run("IP 직접 표기", "http://" + TestServerClassifier.SERVER_IP + "/", PROPERTIES,
                new TestServerClassifier(), dns, sockets);
        assertThat(result).isEqualTo("성공");
        assertThat(dns.asked).isEmpty();
        assertThat(sockets.connected).hasSize(1);
    }

    @Test
    void 도메인_응답_종류별로_검증한_주소로만_연결한다() {
        // 공인만, 공인+사설 섞임, IPv4+IPv6 함께
        server.enqueue(html("공인"));
        server.enqueue(html("이중"));
        assertThat(run("공인만", "http://ok.test/", PROPERTIES)).isEqualTo("성공");
        assertThat(runBlocked("공인+사설", "http://mixed.test/")).isEqualTo("SSRF_BLOCKED");
        assertThat(run("IPv4+IPv6", "http://dual.test/", PROPERTIES)).isEqualTo("성공");
        // 사설이 섞인 응답에는 연결 시도가 없다
        assertThat(blockingSockets.attempts).isEmpty();
        assertThat(sockets.attempts).hasSize(2);
    }

    @Test
    void DNS_응답이_바뀌어도_검증한_주소로만_연결하고_다시_물으면_다시_검사한다() {
        // 첫 조회는 공인(테스트 서버), 그다음은 127.0.0.1. 같은 호스트로 리다이렉트하면 DNS를 다시 묻고 그때 막힌다
        server.enqueue(new MockResponse.Builder().code(302).setHeader("Location", "/again").build());
        String result = run("DNS 리바인딩", "http://rebind.test/", PROPERTIES);
        assertThat(result).isEqualTo("SSRF_BLOCKED");
        assertThat(dns.asked).containsExactly("rebind.test", "rebind.test");
        assertThat(sockets.connected).hasSize(1);
        assertThat(sockets.connected.get(0).getAddress().getHostAddress()).isEqualTo(TestServerClassifier.SERVER_IP);
    }

    @Test
    void 내부망_리다이렉트_압축_폭탄_대용량_응답_지연을_막는다() throws IOException {
        server.enqueue(new MockResponse.Builder().code(302).setHeader("Location", "http://10.0.0.1/").build()); // secret-scan:allow
        assertThat(run("내부망 리다이렉트", "http://ok.test/", PROPERTIES)).isEqualTo("SSRF_BLOCKED");

        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html")
                .setHeader("Content-Encoding", "gzip").body(gzipZeros(50)).build());
        assertThat(run("압축 폭탄(50MB→gzip)", "http://ok.test/", PROPERTIES)).isEqualTo("RESPONSE_TOO_LARGE");

        server.enqueue(new MockResponse.Builder().setHeader("Content-Type", "text/html")
                .chunkedBody(new Buffer().write(new byte[6 * 1024 * 1024]), 64 * 1024).build());
        assertThat(run("대용량 응답(6MB)", "http://ok.test/", PROPERTIES)).isEqualTo("RESPONSE_TOO_LARGE");

        FetchProperties oneSecond = new FetchProperties(Duration.ofSeconds(1), 3, 5L * 1024 * 1024);
        server.enqueue(html("늦음").newBuilder().headersDelay(3, TimeUnit.SECONDS).build());
        long started = System.nanoTime();
        assertThat(run("응답 지연(마감 1초, 지연 3초)", "http://ok.test/", oneSecond)).isEqualTo("NETWORK_ERROR");
        assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(2500);
    }

    @Test
    void 실제_연결_IP가_로그에_남는다(CapturedOutput output) {
        // SSRF-11
        server.enqueue(html("기록"));
        assertThat(run("연결 IP 로그", "http://ok.test/", PROPERTIES)).isEqualTo("성공");
        assertThat(output.getAll()).contains("외부 연결 시작 host=ok.test address=" + TestServerClassifier.SERVER_IP);
    }

    // 한 시나리오를 돌리고 결과 줄을 보고서에 더한다. 결과는 "성공" 또는 실패 유형 이름이다
    private String run(String name, String url, FetchProperties properties) {
        return run(name, url, properties, new AddressClassifier(), dns, sockets);
    }

    // 차단 시나리오: 주소 검사·DNS·소켓 모두 운영 분류기만 쓴다(D7 조건 4)
    private String runBlocked(String name, String url) {
        return run(name, url, PROPERTIES, new AddressClassifier(), blockingDns, blockingSockets);
    }

    // 주소 검사에 쓸 분류기를 정해 돌린다. 차단 시나리오는 운영 분류기, 테스트 서버 IP 직접 표기 성공만 테스트 서버 허용 분류기다(D7 조건 4)
    private String run(String name, String url, FetchProperties properties, AddressClassifier urlClassifier,
                       FakeDns dns, TestSocketFactory sockets) {
        // 1. 이번 시나리오 앞까지의 기록 위치를 기억한다
        int askedBefore = dns.asked.size();
        int attemptsBefore = sockets.attempts.size();
        // 2. 운영 빌더 그대로의 클라이언트로 가져온다
        OkHttpClient okHttpClient = SafeHttpClientConfig.baseBuilder(dns, sockets).build();
        SafeHttpClient client = new SafeHttpClient(okHttpClient, urlClassifier, properties);
        String result;
        try {
            client.fetch(url);
            result = "성공";
        } catch (FetchException e) {
            result = e.getError().name();
        }
        // 3. 이번 시나리오에서 생긴 DNS 조회와 연결 시도를 보고서에 적는다
        List<String> attempts = new ArrayList<>();
        for (int i = attemptsBefore; i < sockets.attempts.size(); i++) {
            attempts.add(describe(sockets.attempts.get(i)));
        }
        String attemptText = "없음";
        if (!attempts.isEmpty()) {
            attemptText = String.join(", ", attempts);
        }
        REPORT.add("| " + name + " | `" + url + "` | " + result + " | " + (dns.asked.size() - askedBefore) + "회 | "
                + attemptText + " |");
        return result;
    }

    private static String describe(SocketAddress address) {
        InetSocketAddress socketAddress = (InetSocketAddress) address;
        return socketAddress.getAddress().getHostAddress() + ":" + socketAddress.getPort();
    }

    private static MockResponse html(String body) {
        return new MockResponse.Builder().setHeader("Content-Type", "text/html").body(body).build();
    }

    // 0으로 채운 megabytes MB를 gzip으로 압축한다
    private static Buffer gzipZeros(int megabytes) throws IOException {
        Buffer compressed = new Buffer();
        try (BufferedSink gzip = Okio.buffer(new GzipSink(compressed))) {
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < megabytes; i++) {
                gzip.write(zeros);
            }
        }
        return compressed;
    }
}
