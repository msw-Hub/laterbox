package com.laterbox.infra.http;

import okhttp3.ConnectionPool;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.Proxy;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 외부 URL 수집에 쓰는 OkHttp 클라이언트 설정(PRD 5.2 SSRF-07·11, Task 049). 외부 요청은 이 빈 하나만 거친다.
 *
 * <p>설정마다 막는 우회:
 * <ul>
 *   <li>NO_PROXY: JVM이나 환경의 프록시 설정을 타면 연결 직전 검사가 프록시 주소만 보게 된다</li>
 *   <li>HTTP/1.1만, 연결 풀 0, {@code Connection: close}: 앞 요청의 연결을 다시 써서 DNS·연결 검사를 건너뛰지 않게 한다</li>
 *   <li>자동 리다이렉트 끔: 리다이렉트마다 주소 검사를 다시 하도록 직접 따라간다(Task 050)</li>
 *   <li>자동 재시도·동시 연결 시도 끔(결정 D5, N2): 차단된 뒤 다른 주소로 다시 붙지 않고, 연결 기록이 하나로 분명하다</li>
 * </ul>
 */
@Configuration
public class SafeHttpClientConfig {

    /** 운영 빈: 실제 DNS와 실제 소켓 검사를 쓴다. */
    @Bean
    public OkHttpClient safeOkHttpClient(SafeDns safeDns, SafeSocketFactory safeSocketFactory) {
        return baseBuilder(safeDns, safeSocketFactory).build();
    }

    /**
     * SSRF 설정을 모두 넣은 빌더. 테스트도 이 빌더를 그대로 쓰고 DNS 조회 함수와 연결 포트만 바꾼다(결정 D7).
     */
    public static OkHttpClient.Builder baseBuilder(Dns dns, SafeSocketFactory socketFactory) {
        return new OkHttpClient.Builder()
                .dns(dns)                                        // SSRF-04: 받은 주소를 모두 검사하는 DNS
                .socketFactory(socketFactory)                    // SSRF-06: 연결 직전 검사
                .proxy(Proxy.NO_PROXY)                           // SSRF-07: 프록시를 타지 않는다
                .protocols(List.of(Protocol.HTTP_1_1))           // SSRF-07: HTTP/2 연결 공유를 쓰지 않는다
                .connectionPool(new ConnectionPool(0, 1, TimeUnit.SECONDS)) // SSRF-07: 연결을 남겨 두지 않는다
                .addInterceptor(new ConnectionCloseInterceptor()) // SSRF-07: 요청마다 Connection: close
                .followRedirects(false)                          // SSRF-08: 리다이렉트는 직접 따라간다(Task 050)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)                 // 결정 D5: 연결 실패·차단 뒤 다른 주소로 다시 붙지 않는다
                .fastFallback(false)                             // N2: 여러 주소에 동시에 연결해 보지 않는다
                .eventListener(new ConnectionLogListener());     // SSRF-11: 실제 연결 IP를 기록한다
    }
}
