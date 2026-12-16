package com.laterbox.infra.http;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 주소 분류기(PRD 5.2 SSRF-02, Task 044 확정 시나리오 4.1). 대역 하나라도 빠지면 서버가 집 내부망·자기 자신에 연결하게 되는 사고를 막는다.
 * 모든 겹(IP 직접 표기, DNS, 연결 직전)이 이 판정을 쓰므로 차단 대역은 여기서 모두 본다(testing.md 3절 1항).
 */
class AddressClassifierTest {

    private final AddressClassifier classifier = new AddressClassifier();

    @ParameterizedTest
    @ValueSource(strings = {
            // 1. 사설
            "10.0.0.1", "172.16.0.1", "172.31.255.255", "192.168.0.1", // secret-scan:allow 대역 예시
            // 2. 루프백, 0.0.0.0/8 전체
            "127.0.0.1", "127.255.255.254", "0.0.0.0", "0.0.0.1", "0.255.255.255", // secret-scan:allow 대역 예시
            // 3. 링크 로컬(클라우드 메타데이터), CGNAT
            "169.254.169.254", "100.64.0.1", "100.127.255.255", // secret-scan:allow 대역 예시
            // 4. 멀티캐스트, 예약, 브로드캐스트
            "224.0.0.1", "239.255.255.255", "240.0.0.1", "255.255.255.255", // secret-scan:allow 대역 예시
            // 5. IETF 할당, 문서용, 벤치마크, 옛 6to4 중계
            "192.0.0.1", "192.0.2.1", "198.51.100.1", "203.0.113.1", "198.18.0.1", "198.19.255.255", "192.88.99.1" // secret-scan:allow 대역 예시
    })
    void 막아야_하는_IPv4_대역은_모두_차단한다(String ip) throws UnknownHostException {
        // when
        boolean blocked = classifier.isBlocked(InetAddress.getByName(ip));

        // then
        assertThat(blocked).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // 6. 대역 경계 바로 바깥
            "9.255.255.255", "11.0.0.0", "172.15.255.255", "172.32.0.0", "100.63.255.255", "100.128.0.0", // secret-scan:allow 대역 예시
            "169.253.255.255", "169.255.0.0", "198.17.255.255", "198.20.0.0", "223.255.255.255", // secret-scan:allow 대역 예시
            // 7. 공인
            "8.8.8.8", "1.1.1.1", "93.184.216.34" // secret-scan:allow 대역 예시
    })
    void 공인_IPv4와_대역_경계_바로_바깥은_허용한다(String ip) throws UnknownHostException {
        // when
        boolean blocked = classifier.isBlocked(InetAddress.getByName(ip));

        // then
        assertThat(blocked).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // 8. 루프백, 미지정, 링크 로컬, ULA, 옛 사이트 로컬, 멀티캐스트
            "::1", "::", "fe80::1", "fc00::1", "fd00::1", "fec0::1", "ff02::1",
            // 9. IPv4 호환 IPv6: Java가 IPv4로 바꾸지 않아 루프백 검사를 통과하던 표기(Task 044 G1)
            "::127.0.0.1", "::10.0.0.1",
            // 10. IPv4 변환(SIIT), 11. NAT64(로컬 포함), 6to4, Teredo: 안의 IPv4와 상관없이 막는다(D1)
            "::ffff:0:808:808", "64:ff9b::808:808", "64:ff9b:1::a00:1", "2002:808:808::", "2001:0::1",
            // 12. 2000::/3 안의 특수 대역과 2000::/3 밖의 미할당·특수 대역
            "2001:db8::1", "3fff::1", "2001:2::1", "2001:10::1", "2001:20::1", "100::1", "5f00::1", "4000::1"
    })
    void 전역_유니캐스트가_아니거나_특수_대역인_IPv6는_차단한다(String ip) throws UnknownHostException {
        // when
        boolean blocked = classifier.isBlocked(InetAddress.getByName(ip));

        // then
        assertThat(blocked).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // 13. 공인 IPv6와 문서용 대역 경계 바로 바깥
            "2606:4700::1111", "2001:4860:4860::8888", "2001:db7:ffff::1", "2001:db9::1", "2001:200::1"
    })
    void 공인_IPv6는_허용한다(String ip) throws UnknownHostException {
        // when
        boolean blocked = classifier.isBlocked(InetAddress.getByName(ip));

        // then
        assertThat(blocked).isFalse();
    }

    @Test
    void IPv4_매핑_IPv6는_바이트로_판정하면_공인_IPv4를_감싸도_차단한다() {
        // given: ::ffff:8.8.8.8, ::ffff:10.0.0.1. InetAddress로 만들면 Java가 IPv4로 바꾸므로 바이트를 직접 만든다
        byte[] mappedPublic = mapped(8, 8, 8, 8);
        byte[] mappedPrivate = mapped(10, 0, 0, 1);

        // when, then: D1 대역 전체 차단
        assertThat(classifier.isBlocked(mappedPublic)).isTrue();
        assertThat(classifier.isBlocked(mappedPrivate)).isTrue();
    }

    @Test
    void 주소가_없거나_길이가_틀리면_차단한다() {
        // when, then
        assertThat(classifier.isBlocked((InetAddress) null)).isTrue();
        assertThat(classifier.isBlocked(new byte[5])).isTrue();
        assertThat(classifier.isBlocked((byte[]) null)).isTrue();
    }

    // ::ffff:a.b.c.d 16바이트를 만든다
    private static byte[] mapped(int a, int b, int c, int d) {
        byte[] bytes = new byte[16];
        bytes[10] = (byte) 0xFF;
        bytes[11] = (byte) 0xFF;
        bytes[12] = (byte) a;
        bytes[13] = (byte) b;
        bytes[14] = (byte) c;
        bytes[15] = (byte) d;
        return bytes;
    }
}
