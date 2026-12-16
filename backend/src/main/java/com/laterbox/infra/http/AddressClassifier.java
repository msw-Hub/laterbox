package com.laterbox.infra.http;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/**
 * 주소 분류기(PRD 5.2 SSRF-02, Task 045). IP 주소 하나를 보고 서버가 연결해도 되는 주소인지 판정한다.
 * SafeHttpClient의 모든 겹(IP 직접 표기 검사, DNS 검사, 연결 직전 검사)이 이 판정 하나를 함께 쓴다.
 *
 * <p>판정 방식(Task 044 결정 D1·D2, 2026-12-16):
 * <ul>
 *   <li>IPv4: 막을 대역을 나열한다(IANA IPv4 special-purpose 레지스트리 + 멀티캐스트·예약).</li>
 *   <li>IPv6: 전역 유니캐스트 {@code 2000::/3}만 허용하고, 그 안의 특수 대역을 뺀다. 나열 방식은 빠뜨리기 쉬워서
 *       허용 목록으로 한다. IPv4를 감싼 IPv6(매핑 {@code ::ffff:0:0/96}, 호환 {@code ::/96}, NAT64 {@code 64:ff9b::/96},
 *       6to4 {@code 2002::/16}, Teredo {@code 2001::/32})는 안의 IPv4와 상관없이 대역 전체가 막힌다.</li>
 * </ul>
 *
 * <p>예: {@code 10.0.0.1} → 차단, {@code 8.8.8.8} → 허용, {@code ::127.0.0.1} → 차단, {@code 2606:4700::1111} → 허용.
 *
 * <p>테스트에서 테스트 서버 주소만 허용하는 분류기로 바꿔 끼울 수 있도록 final로 두지 않는다. 그런 분류기는 테스트 코드에만 둔다
 * (Task 044 결정 D7).
 */
@Component
public class AddressClassifier {

    // IPv4에서 막는 대역 (IANA IPv4 special-purpose 레지스트리 기준, 2026-12-16 확인)
    private static final List<Cidr> BLOCKED_V4 = List.of(
            Cidr.parse("0.0.0.0/8"),        // 이 네트워크(0.0.0.0 포함)
            Cidr.parse("10.0.0.0/8"),       // 사설
            Cidr.parse("100.64.0.0/10"),    // CGNAT(Tailscale도 이 대역을 쓴다)
            Cidr.parse("127.0.0.0/8"),      // 루프백
            Cidr.parse("169.254.0.0/16"),   // 링크 로컬(클라우드 메타데이터 169.254.169.254) (secret-scan:allow 대역 예시)
            Cidr.parse("172.16.0.0/12"),    // 사설(Docker 기본 네트워크)
            Cidr.parse("192.0.0.0/24"),     // IETF 프로토콜 할당 (secret-scan:allow 대역 예시)
            Cidr.parse("192.0.2.0/24"),     // 문서용 TEST-NET-1
            Cidr.parse("192.88.99.0/24"),   // 옛 6to4 중계 (secret-scan:allow 대역 예시)
            Cidr.parse("192.168.0.0/16"),   // 사설(집 공유기)
            Cidr.parse("198.18.0.0/15"),    // 벤치마크 (secret-scan:allow 대역 예시)
            Cidr.parse("198.51.100.0/24"),  // 문서용 TEST-NET-2
            Cidr.parse("203.0.113.0/24"),   // 문서용 TEST-NET-3
            Cidr.parse("224.0.0.0/4"),      // 멀티캐스트 (secret-scan:allow 대역 예시)
            Cidr.parse("240.0.0.0/4")       // 예약(255.255.255.255 브로드캐스트 포함) (secret-scan:allow 대역 예시)
    );

    // IPv6에서 허용하는 유일한 범위: 전역 유니캐스트
    private static final Cidr GLOBAL_UNICAST_V6 = Cidr.parse("2000::/3");

    // 2000::/3 안에서도 막는 대역
    private static final List<Cidr> BLOCKED_V6_IN_GLOBAL = List.of(
            Cidr.parse("2001::/23"),        // IETF 프로토콜 할당(Teredo 2001::/32, 벤치마크 2001:2::/48, ORCHID 2001:10::/28·2001:20::/28 포함)
            Cidr.parse("2001:db8::/32"),    // 문서용
            Cidr.parse("2002::/16"),        // 6to4
            Cidr.parse("3fff::/20")         // 문서용(RFC 9637)
    );

    /**
     * 이 주소로 연결하면 안 되면 true다.
     * Java는 {@code ::ffff:a.b.c.d}를 IPv4 주소로 바꿔 넘기므로, 그 경우에는 안의 IPv4로 판정된다.
     * 주소 글자를 IP로 풀 때는 {@link #isBlocked(byte[])}로 바뀌기 전 바이트를 직접 판정한다.
     */
    public boolean isBlocked(InetAddress address) {
        if (address == null) {
            return true;
        }
        return isBlocked(address.getAddress());
    }

    /**
     * 4바이트(IPv4) 또는 16바이트(IPv6) 주소로 판정한다. 없거나 길이가 다르면 막는다.
     */
    public boolean isBlocked(byte[] address) {
        // 0. 주소가 없으면 막는다(판정할 수 없으면 막는 쪽으로)
        if (address == null) {
            return true;
        }
        // 1. IPv4는 막는 대역 중 하나에 들면 막는다
        if (address.length == 4) {
            return matchesAny(BLOCKED_V4, address);
        }
        // 2. IPv6는 전역 유니캐스트 밖이면 모두 막는다(루프백, 링크 로컬, ULA, 멀티캐스트, IPv4를 감싼 주소 등)
        if (address.length == 16) {
            if (!GLOBAL_UNICAST_V6.matches(address)) {
                return true;
            }
            // 3. 전역 유니캐스트 안에서도 특수 대역이면 막는다
            return matchesAny(BLOCKED_V6_IN_GLOBAL, address);
        }
        // 4. 그 밖의 길이는 주소가 아니다
        return true;
    }

    // 목록의 대역 중 하나에 들어가는지 본다
    private static boolean matchesAny(List<Cidr> ranges, byte[] address) {
        for (Cidr range : ranges) {
            if (range.matches(address)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 주소 대역 하나(예: {@code 10.0.0.0/8}). 앞에서부터 prefixLength 비트가 같으면 그 대역에 든다.
     */
    record Cidr(byte[] network, int prefixLength) {

        // "주소/비트 수" 글자를 대역으로 바꾼다. 상수 정의에만 쓰므로 잘못된 글자는 기동 실패로 드러낸다
        static Cidr parse(String text) {
            int slash = text.indexOf('/');
            byte[] network = literalToBytes(text.substring(0, slash));
            int prefixLength = Integer.parseInt(text.substring(slash + 1));
            return new Cidr(network, prefixLength);
        }

        // 주소가 이 대역에 드는지 본다. IPv4와 IPv6처럼 길이가 다르면 들지 않는다
        boolean matches(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            // 1. 통째로 같은 바이트를 먼저 비교한다
            int fullBytes = prefixLength / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (address[i] != network[i]) {
                    return false;
                }
            }
            // 2. 남은 비트가 있으면 그 바이트의 앞쪽 비트만 비교한다
            int remainingBits = prefixLength % 8;
            if (remainingBits == 0) {
                return true;
            }
            int mask = (0xFF << (8 - remainingBits)) & 0xFF;
            return (address[fullBytes] & mask) == (network[fullBytes] & mask);
        }

        // IP 글자(숫자 표기)만 바이트로 바꾼다. InetAddress.getByName은 IP 글자면 DNS를 조회하지 않는다
        private static byte[] literalToBytes(String literal) {
            try {
                InetAddress address = InetAddress.getByName(literal);
                byte[] bytes = address.getAddress();
                // Java는 ::ffff:a.b.c.d를 IPv4로 바꿔 버린다. IPv6 대역 상수가 그렇게 바뀌면 판정이 어긋나므로 기동을 멈춘다
                if (literal.contains(":") && bytes.length == 4) {
                    throw new IllegalArgumentException("IPv6 대역이 IPv4로 바뀌었다: " + literal);
                }
                return bytes;
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("주소 대역 글자 오류: " + literal, e);
            }
        }
    }
}
