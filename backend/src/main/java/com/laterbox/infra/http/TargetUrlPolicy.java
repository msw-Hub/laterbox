package com.laterbox.infra.http;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 요청할 주소의 형식·호스트 검사(PRD 5.2 SSRF-01·03, Task 046). 저장할 때(FR-02 동기 400)와 리다이렉트를 따를 때(Task 050)
 * 같은 규칙으로 판정한다.
 *
 * <p>OkHttp는 IP로 적힌 호스트에는 DNS 검사({@code Dns})를 거치지 않으므로, IP 표기는 요청 전에 여기서 막아야 한다.
 * 10진수 한 덩어리({@code 2130706433})나 8·16진수({@code 0177.0.0.1}, {@code 0x7f000001})처럼 표준이 아닌 IPv4 표기는
 * 해석기마다 다르게 읽으므로, 실제 주소로 풀지 않고 표기 자체를 거부한다(Task 044 시나리오 15).
 */
public final class TargetUrlPolicy {

    // 표준 IPv4 점 네 개 표기(각 0~255, 앞에 0을 붙이지 않음)
    private static final Pattern STANDARD_IPV4 = Pattern.compile(
            "(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])(\\.(25[0-5]|2[0-4][0-9]|1[0-9]{2}|[1-9]?[0-9])){3}");

    // 숫자 IP처럼 보이는 글자만으로 된 호스트(10·8·16진수와 점)
    private static final Pattern NUMERIC_LIKE = Pattern.compile("[0-9a-fx.]+");

    // IPv6 글자에 쓰이는 문자(16진수, 콜론, IPv4 끝부분의 점)
    private static final Pattern IPV6_CHARS = Pattern.compile("[0-9a-f:.]+");

    private TargetUrlPolicy() {
    }

    /** 호스트 판정 결과. */
    public enum HostVerdict {
        DOMAIN,     // 도메인 이름. DNS 단계(Task 047)가 이어서 검사한다
        PUBLIC_IP,  // 허용되는 IP 직접 표기
        BLOCKED,    // 차단 대역 IP, localhost (SSRF_BLOCKED)
        MALFORMED   // 해석기마다 다르게 읽을 수 있는 표기 (INVALID_URL)
    }

    /**
     * 스킴과 포트 짝이 맞는지 본다(Task 044 결정 D4). http는 80, https는 443만 허용한다. 포트를 적지 않으면 -1이다.
     * 예: (http, -1) → true, (https, 443) → true, (http, 443) → false, (ftp, -1) → false.
     */
    public static boolean isAllowedSchemeAndPort(String scheme, int port) {
        if (scheme == null) {
            return false;
        }
        String lower = scheme.toLowerCase(Locale.ROOT);
        if (lower.equals("http")) {
            return port == -1 || port == 80;
        }
        if (lower.equals("https")) {
            return port == -1 || port == 443;
        }
        return false;
    }

    /**
     * 호스트 글자를 판정한다. IPv6는 대괄호를 포함한 형태({@code [::1]})로 받는다.
     * 예: {@code example.com} → DOMAIN, {@code 93.184.216.34} → PUBLIC_IP, {@code 127.0.0.1} → BLOCKED, // secret-scan:allow 예시 주소
     * {@code 2130706433} → MALFORMED, {@code localhost} → BLOCKED.
     */
    public static HostVerdict checkHost(String host, AddressClassifier classifier) {
        // 1. 호스트가 없으면 형식 오류다
        if (host == null || host.isEmpty()) {
            return HostVerdict.MALFORMED;
        }
        String lower = host.toLowerCase(Locale.ROOT);

        // 2. IPv6. java.net.URI는 대괄호를 붙여 주고, OkHttp HttpUrl.host()는 대괄호를 떼어 준다. 둘 다 같은 길로 판정한다
        if (lower.startsWith("[")) {
            return checkIpv6(lower, classifier);
        }
        if (lower.contains(":") || lower.contains("]")) {
            return checkIpv6("[" + lower + "]", classifier);
        }

        // 3. 끝 점(FQDN 표기)은 떼고 본다. "127.0.0.1."이나 "localhost."로 피하지 못하게 한다
        String name = lower;
        if (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1);
        }
        if (name.isEmpty() || name.endsWith(".")) {
            return HostVerdict.MALFORMED;
        }

        // 4. localhost와 그 아래 이름은 DNS를 묻지 않고 막는다(RFC 6761 예약 이름, 결정 D3)
        if (name.equals("localhost") || name.endsWith(".localhost")) {
            return HostVerdict.BLOCKED;
        }

        // 5. 표준 IPv4 표기면 분류기로 판정한다
        if (STANDARD_IPV4.matcher(name).matches()) {
            if (classifier.isBlocked(ipv4Bytes(name))) {
                return HostVerdict.BLOCKED;
            }
            return HostVerdict.PUBLIC_IP;
        }

        // 6. 마지막 이름이 숫자로 시작하는 숫자 모양 호스트는 표준이 아닌 IP 표기로 보고 거부한다
        if (NUMERIC_LIKE.matcher(name).matches() && lastLabelStartsWithDigit(name)) {
            return HostVerdict.MALFORMED;
        }

        // 7. 나머지는 도메인 이름이다
        return HostVerdict.DOMAIN;
    }

    // [IPv6] 표기를 판정한다
    private static HostVerdict checkIpv6(String bracketed, AddressClassifier classifier) {
        // 1. 닫는 대괄호가 없거나 zone id(%)가 있으면 거부한다(fe80::1%25eth0)
        if (!bracketed.endsWith("]") || bracketed.contains("%")) {
            return HostVerdict.MALFORMED;
        }
        // 2. 안쪽이 IPv6 글자(16진수, 콜론, IPv4 끝부분의 점)만으로 되어 있고 콜론이 있어야 한다. 그래야 DNS 조회로 새지 않는다
        String literal = bracketed.substring(1, bracketed.length() - 1);
        if (!literal.contains(":") || !IPV6_CHARS.matcher(literal).matches()) {
            return HostVerdict.MALFORMED;
        }
        // 3. 대괄호를 붙인 채로 푼다. JDK는 대괄호로 감싼 글자를 IPv6 숫자로만 해석하고 DNS를 묻지 않는다
        InetAddress address;
        try {
            address = InetAddress.getByName(bracketed);
        } catch (UnknownHostException e) {
            return HostVerdict.MALFORMED;
        }
        // 4. Java가 IPv4로 바꿔 돌려줬다면 IPv4 매핑(::ffff:a.b.c.d)이다. 안의 주소와 상관없이 막는다(결정 D1)
        if (address instanceof Inet4Address) {
            return HostVerdict.BLOCKED;
        }
        // 5. 나머지는 분류기로 판정한다
        if (classifier.isBlocked(address)) {
            return HostVerdict.BLOCKED;
        }
        return HostVerdict.PUBLIC_IP;
    }

    // 표준 IPv4 글자를 4바이트로 바꾼다(정규식을 통과한 글자만 받는다)
    private static byte[] ipv4Bytes(String dotted) {
        String[] parts = dotted.split("\\.");
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            bytes[i] = (byte) Integer.parseInt(parts[i]);
        }
        return bytes;
    }

    // 마지막 이름(점 뒤)이 숫자로 시작하는지 본다. 실제 최상위 도메인은 숫자로 시작하지 않는다
    private static boolean lastLabelStartsWithDigit(String name) {
        String last = name.substring(name.lastIndexOf('.') + 1);
        return !last.isEmpty() && Character.isDigit(last.charAt(0));
    }
}
