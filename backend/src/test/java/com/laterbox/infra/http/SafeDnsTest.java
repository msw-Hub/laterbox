package com.laterbox.infra.http;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * DNS 겹(PRD 5.2 SSRF-04, Task 044 확정 시나리오 4.3). 공인 주소 사이에 내부 주소를 섞은 DNS 응답이나 Docker 내부 이름으로
 * 서버가 내부망에 연결되는 사고, 그리고 일시적인 DNS 실패를 영구 실패로 처리하는 사고를 막는다.
 * 실제 DNS 대신 조회 함수 하나만 바꾼 가짜를 쓴다(결정 D7 조건 2). 분류 규칙은 운영 그대로다.
 */
class SafeDnsTest {

    private final FakeDns dns = new FakeDns();

    @Test
    void 공인_주소만_받으면_그대로_돌려준다() throws Exception { // secret-scan:allow 아래 주소는 모두 예시
        // given: 21. 공인 하나, 23. 공인 IPv4 + 공인 IPv6
        dns.answer("ok.test", "8.8.8.8");
        dns.answer("dual.test", "8.8.8.8", "2606:4700::1111");

        // when
        List<InetAddress> single = dns.lookup("ok.test");
        List<InetAddress> dual = dns.lookup("dual.test");

        // then
        assertThat(single).containsExactly(address("8.8.8.8"));
        assertThat(dual).containsExactly(address("8.8.8.8"), address("2606:4700::1111"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"mixed.test", "mixed-first.test", "dual-bad.test", "ollama", "db", "host.docker.internal"})
    void 차단_대역이_하나라도_섞이면_전체를_거부한다(String host) {
        // given: 22. 공인+사설(순서 둘 다), 24. 공인 IPv4 + IPv6 루프백, 25. Docker 내부 이름
        dns.answer("mixed.test", "8.8.8.8", "10.0.0.5"); // secret-scan:allow
        dns.answer("mixed-first.test", "10.0.0.5", "8.8.8.8"); // secret-scan:allow
        dns.answer("dual-bad.test", "8.8.8.8", "::1");
        dns.answer("ollama", "172.18.0.3"); // secret-scan:allow
        dns.answer("db", "172.18.0.2"); // secret-scan:allow
        dns.answer("host.docker.internal", "192.168.65.254"); // secret-scan:allow

        // when, then
        assertThatThrownBy(() -> dns.lookup(host)).isInstanceOf(SsrfBlockedException.class);
    }

    @Test
    void localhost는_DNS를_묻기_전에_거부한다() {
        // when, then: 18. 결정 D3
        assertThatThrownBy(() -> dns.lookup("localhost")).isInstanceOf(SsrfBlockedException.class);
        assertThatThrownBy(() -> dns.lookup("foo.localhost")).isInstanceOf(SsrfBlockedException.class);
        assertThat(dns.asked).isEmpty();
    }

    @Test
    void 빈_응답과_조회_실패는_차단이_아니라_재시도할_조회_실패다() {
        // given: 26. 결정 D6
        dns.answer("empty.test");

        // when, then: SsrfBlockedException(즉시 실패)이 아닌 UnknownHostException(재시도)
        assertThatThrownBy(() -> dns.lookup("empty.test"))
                .isInstanceOf(UnknownHostException.class)
                .isNotInstanceOf(SsrfBlockedException.class);
        assertThatThrownBy(() -> dns.lookup("unknown.test"))
                .isInstanceOf(UnknownHostException.class)
                .isNotInstanceOf(SsrfBlockedException.class);
    }

    // IP 글자를 DNS 조회 없이 주소로 만든다
    private static InetAddress address(String ip) throws UnknownHostException {
        return InetAddress.getByName(ip);
    }

    /** 조회 함수만 바꾼 SafeDns. 이름마다 정해 둔 응답을 돌려주고, 물어본 이름을 기록한다. */
    private static class FakeDns extends SafeDns {

        private final Map<String, InetAddress[]> answers = new HashMap<>();
        private final List<String> asked = new ArrayList<>();

        FakeDns() {
            super(new AddressClassifier());
        }

        void answer(String host, String... ips) {
            InetAddress[] addresses = new InetAddress[ips.length];
            for (int i = 0; i < ips.length; i++) {
                try {
                    addresses[i] = InetAddress.getByName(ips[i]);
                } catch (UnknownHostException e) {
                    throw new IllegalArgumentException(e);
                }
            }
            answers.put(host, addresses);
        }

        @Override
        protected InetAddress[] resolve(String hostname) throws UnknownHostException {
            asked.add(hostname);
            InetAddress[] found = answers.get(hostname);
            if (found == null) {
                throw new UnknownHostException("가짜 DNS에 없는 이름: " + hostname);
            }
            return found;
        }
    }
}
