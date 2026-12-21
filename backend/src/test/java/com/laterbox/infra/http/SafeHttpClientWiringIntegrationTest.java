package com.laterbox.infra.http;

import com.laterbox.support.IntegrationTestSupport;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.InetAddress;
import java.net.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 실제로 뜬 애플리케이션의 수집 클라이언트가 SSRF 설정을 모두 갖췄는지(Task 052, 결정 D7 조건 3·5). 테스트용 클라이언트만 안전하고
 * 운영 빈은 설정이 빠졌거나 테스트용 부품이 섞인 채 뜨는 사고를 막는다.
 * {@code SafeHttpClient.fetch}는 IP 표기·localhost를 DNS 전에 막으므로, 운영 OkHttp 빈도 직접 불러 DNS·소켓 겹이 따로 막는지 본다.
 */
class SafeHttpClientWiringIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private SafeHttpClient safeHttpClient;

    @Autowired
    private OkHttpClient safeOkHttpClient;

    @Autowired
    private AddressClassifier addressClassifier;

    @Autowired
    private SafeDns safeDns;

    @Autowired
    private SafeSocketFactory safeSocketFactory;

    @Test
    void 운영_빈은_운영_부품만_쓰고_프록시_재사용_자동_리다이렉트_재시도를_모두_끈다() {
        // 테스트 하위 클래스(FakeDns, TestSocketFactory, TestServerClassifier)가 섞이지 않았다
        assertThat(addressClassifier).isExactlyInstanceOf(AddressClassifier.class);
        assertThat(safeDns).isExactlyInstanceOf(SafeDns.class);
        assertThat(safeSocketFactory).isExactlyInstanceOf(SafeSocketFactory.class);
        assertThat(safeOkHttpClient.dns()).isSameAs(safeDns);
        assertThat(safeOkHttpClient.socketFactory()).isSameAs(safeSocketFactory);
        // SSRF-07 설정
        assertThat(safeOkHttpClient.proxy()).isEqualTo(Proxy.NO_PROXY);
        assertThat(safeOkHttpClient.protocols()).isEqualTo(List.of(Protocol.HTTP_1_1));
        assertThat(safeOkHttpClient.connectionPool().idleConnectionCount()).isZero();
        boolean hasConnectionClose = false;
        for (Interceptor interceptor : safeOkHttpClient.interceptors()) {
            if (interceptor instanceof ConnectionCloseInterceptor) {
                hasConnectionClose = true;
            }
        }
        assertThat(hasConnectionClose).isTrue();
        assertThat(safeOkHttpClient.followRedirects()).isFalse();
        assertThat(safeOkHttpClient.followSslRedirects()).isFalse();
        assertThat(safeOkHttpClient.retryOnConnectionFailure()).isFalse();
    }

    @Test
    void 운영_SafeHttpClient는_내부_주소로_요청하지_않는다() {
        // 주소 글자 검사(checkTarget)에서 막힌다. 127.0.0.2는 테스트에서만 허용하는 주소라 운영에서는 막혀야 한다
        String[] urls = {"http://localhost/", "http://2130706433/", "http://127.0.0.1/", "http://127.0.0.2/",
                "http://[::1]/", "http://169.254.169.254/"}; // secret-scan:allow 예시 주소
        for (String url : urls) {
            assertThatThrownBy(() -> safeHttpClient.fetch(url))
                    .isInstanceOfSatisfying(FetchException.class,
                            e -> assertThat(e.getError()).isEqualTo(FetchError.SSRF_BLOCKED));
        }
        // 80·443이 아닌 포트는 주소 형식 위반으로 먼저 막힌다
        assertThatThrownBy(() -> safeHttpClient.fetch("http://127.0.0.1:8080/"))
                .isInstanceOfSatisfying(FetchException.class,
                        e -> assertThat(e.getError()).isEqualTo(FetchError.INVALID_URL));
    }

    @Test
    void 운영_OkHttp_빈은_글자_검사_없이_불려도_DNS와_소켓_겹에서_막는다() {
        // IP 표기는 OkHttp가 DNS를 거치지 않으므로 소켓 겹이, localhost는 SafeDns가 막는다(D7 조건 3)
        String[] urls = {"http://127.0.0.1/", "http://127.0.0.2/", "http://[::1]/", "http://localhost/",
                "http://127.0.0.1:8080/", "http://10.0.0.5/"}; // secret-scan:allow 예시 주소
        for (String url : urls) {
            assertThatThrownBy(() -> {
                try (Response response = safeOkHttpClient.newCall(new Request.Builder().url(url).build()).execute()) {
                    response.body().string();
                }
            }).isInstanceOf(SsrfBlockedException.class);
        }
    }

    @Test
    void 실제_운영체제_DNS가_돌려준_localhost_주소는_모두_차단_대역이다() throws Exception {
        // D7 조건 5. 가짜 없이 운영 조회 함수를 그대로 부른다
        InetAddress[] resolved = safeDns.resolve("localhost");

        assertThat(resolved).isNotEmpty();
        for (InetAddress address : resolved) {
            assertThat(addressClassifier.isBlocked(address)).isTrue();
        }
    }
}
