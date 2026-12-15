package com.laterbox.infra.http;

import com.laterbox.support.IntegrationTestSupport;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 실제로 뜬 애플리케이션의 수집 클라이언트가 SSRF 설정을 모두 갖췄는지(Task 052, 결정 D7 조건 3·5). 테스트용 클라이언트만 안전하고
 * 운영 빈은 설정이 빠진 채 뜨는 사고를 막는다. 가짜 DNS·테스트 예외 없이 실제 운영체제 DNS 경로로 막히는지도 본다.
 */
class SafeHttpClientWiringIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private SafeHttpClient safeHttpClient;

    @Autowired
    private OkHttpClient safeOkHttpClient;

    @Test
    void 운영_빈은_프록시_재사용_자동_리다이렉트_재시도를_모두_끈다() {
        assertThat(safeOkHttpClient.proxy()).isEqualTo(Proxy.NO_PROXY);
        assertThat(safeOkHttpClient.protocols()).isEqualTo(List.of(Protocol.HTTP_1_1));
        assertThat(safeOkHttpClient.followRedirects()).isFalse();
        assertThat(safeOkHttpClient.followSslRedirects()).isFalse();
        assertThat(safeOkHttpClient.retryOnConnectionFailure()).isFalse();
        assertThat(safeOkHttpClient.dns()).isInstanceOf(SafeDns.class);
        assertThat(safeOkHttpClient.socketFactory()).isInstanceOf(SafeSocketFactory.class);
    }

    @Test
    void 운영_빈은_내부_주소로_요청하지_않는다() {
        // 55. 실제 운영체제 DNS 경로 그대로(localhost, 10진수 표기)와 IP 직접 표기
        String[] urls = {"http://localhost/", "http://2130706433/", "http://127.0.0.1/", "http://[::1]/",
                "http://169.254.169.254/"}; // secret-scan:allow 예시 주소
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
}
