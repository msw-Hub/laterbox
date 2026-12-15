package com.laterbox.infra.http;

import com.laterbox.infra.http.TargetUrlPolicy.HostVerdict;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 요청 주소의 호스트·스킴·포트 검사(PRD 5.2 SSRF-01·03, Task 044 확정 시나리오 4.2). OkHttp는 IP 호스트에 DNS 검사를 거치지 않으므로,
 * 이 검사가 IP 표기 변형 하나라도 놓치면 그 주소로 바로 연결되는 사고를 막는다.
 */
class TargetUrlPolicyTest {

    private final AddressClassifier classifier = new AddressClassifier();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = { // secret-scan:allow 아래는 차단 대역 예시 주소
            // 14. 차단 대역 IP 직접 표기
            "127.0.0.1 | BLOCKED",
            "10.0.0.5 | BLOCKED", // secret-scan:allow
            "[::1] | BLOCKED",
            "[fd00::1] | BLOCKED",
            // 15. 표준이 아닌 IPv4 표기는 풀지 않고 거부
            "2130706433 | MALFORMED",
            "0x7f000001 | MALFORMED",
            "017700000001 | MALFORMED",
            "0177.0.0.1 | MALFORMED",
            "0x7f.0.0.1 | MALFORMED",
            "0177.0x0.0.1 | MALFORMED",
            "127.1 | MALFORMED",
            "8.8.8.08 | MALFORMED",
            // 16. IPv6 변형: IPv4 매핑은 공인도 차단(D1), IPv4 호환, 풀어 쓴 루프백
            "[::ffff:127.0.0.1] | BLOCKED",
            "[::FFFF:7F00:1] | BLOCKED",
            "[::ffff:8.8.8.8] | BLOCKED",
            "[::127.0.0.1] | BLOCKED",
            "[0:0:0:0:0:0:7f00:1] | BLOCKED",
            // 17. 끝 점, zone id, 닫히지 않은 대괄호
            "127.0.0.1. | BLOCKED",
            "[fe80::1%25eth0] | MALFORMED",
            "[::1 | MALFORMED",
            "[] | MALFORMED",
            "[example.com] | MALFORMED",
            "[foo:bar] | MALFORMED",
            "::1] | MALFORMED",
            // OkHttp HttpUrl.host()처럼 대괄호 없이 온 IPv6(리다이렉트 검사, Task 050)
            "::1 | BLOCKED",
            "fd00::1 | BLOCKED",
            "::127.0.0.1 | BLOCKED",
            "::ffff:8.8.8.8 | BLOCKED",
            "2606:4700::1111 | PUBLIC_IP",
            "example.com.. | MALFORMED",
            // 18. localhost(D3)
            "localhost | BLOCKED",
            "LOCALHOST. | BLOCKED",
            "foo.localhost | BLOCKED",
            // 20. 허용: 공인 IP, 도메인(끝 점 포함), 숫자로 시작하지만 도메인인 이름
            "93.184.216.34 | PUBLIC_IP", // secret-scan:allow 예시 주소
            "[2606:4700::1111] | PUBLIC_IP",
            "example.com | DOMAIN",
            "example.com. | DOMAIN",
            "123.example.com | DOMAIN",
            "0x.example | DOMAIN",
            "localhost.example.com | DOMAIN"
    })
    void 호스트_표기를_판정한다(String host, HostVerdict expected) {
        // when
        HostVerdict verdict = TargetUrlPolicy.checkHost(host, classifier);

        // then
        assertThat(verdict).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // 19. 스킴과 포트 짝(D4): http는 80, https는 443만
            "http | -1 | true",
            "http | 80 | true",
            "https | -1 | true",
            "HTTPS | 443 | true",
            "http | 443 | false",
            "https | 80 | false",
            "https | 8443 | false",
            "ftp | -1 | false"
    })
    void 스킴과_포트_짝을_판정한다(String scheme, int port, boolean expected) {
        // when, then
        assertThat(TargetUrlPolicy.isAllowedSchemeAndPort(scheme, port)).isEqualTo(expected);
    }
}
