package com.laterbox.article.domain.rule;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 중복 판정용 주소를 만든다(PRD 6.1). 같은 글을 가리키는 주소가 같은 문자열이 되게 한다.
 * 예: HTTPS://Example.COM:443/a?utm_source=x&b=2&a=1#top → https://example.com/a?b=2&a=1
 *
 * <p>경로와 쿼리는 디코딩하지 않는다. 디코딩하면 다른 글이 같은 주소로 합쳐질 수 있다.
 * 웹 표준(RFC 3986 6.2)이 같은 주소로 보는 변환만 더 한다: 빈 경로는 "/", 퍼센트 인코딩의 16진수는 대문자, 쿼리의 빈 조각 제거
 * (개발자 결정 2026-12-16, PR #55 검수).
 * 스킴·포트·userinfo가 허용되는지는 여기서 보지 않는다(저장 요청 검사, Task 035).
 */
public final class UrlNormalizer {

    private UrlNormalizer() {
    }

    /**
     * 주소를 정규화한다. 주소 모양이 아니거나 스킴·호스트가 없으면 IllegalArgumentException이다.
     */
    public static String normalize(String url) {
        // 1. 주소를 나눈다. 앞뒤 공백은 붙여 넣기에서 흔하므로 지우고 본다
        URI uri = parse(url.strip());
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("스킴이나 호스트가 없는 주소");
        }

        // 2. 스킴과 호스트는 대소문자를 구분하지 않으므로 소문자로 맞춘다. 경로는 구분하므로 그대로 둔다
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(scheme).append("://");
        if (uri.getRawUserInfo() != null) {
            result.append(uri.getRawUserInfo()).append('@');
        }
        result.append(uri.getHost().toLowerCase(Locale.ROOT));

        // 3. 스킴의 기본 포트는 적지 않은 것과 같으므로 지운다
        int port = uri.getPort();
        if (port != -1 && !isDefaultPort(scheme, port)) {
            result.append(':').append(port);
        }
        // 4. 빈 경로와 "/"는 같은 페이지다. "/a"와 "/a/"는 다를 수 있으므로 그 밖의 경로는 그대로 둔다
        String rawPath = uri.getRawPath();
        if (rawPath == null || rawPath.isEmpty()) {
            result.append('/');
        } else {
            result.append(uppercasePercentEncoding(rawPath));
        }

        // 5. 추적용 값만 빼고 나머지 쿼리는 순서 그대로 둔다. 프래그먼트(#...)는 서버로 가지 않으므로 버린다
        String query = uppercasePercentEncoding(removeTrackingParameters(uri.getRawQuery()));
        if (!query.isEmpty()) {
            result.append('?').append(query);
        }
        return result.toString();
    }

    // utm_*, fbclid, gclid만 지운다. 이름은 '=' 앞부분이다(값이 없는 a 같은 항목도 이름으로 본다)
    private static String removeTrackingParameters(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        List<String> kept = new ArrayList<>();
        for (String parameter : rawQuery.split("&", -1)) {
            // 끝이나 사이의 빈 조각(a=1& , a=1&&b=2)은 값이 아니다
            if (parameter.isEmpty()) {
                continue;
            }
            String name = parameter;
            int equals = parameter.indexOf('=');
            if (equals >= 0) {
                name = parameter.substring(0, equals);
            }
            if (name.startsWith("utm_") || name.equals("fbclid") || name.equals("gclid")) {
                continue;
            }
            kept.add(parameter);
        }
        return String.join("&", kept);
    }

    // %ed → %ED 처럼 퍼센트 인코딩의 16진수만 대문자로 맞춘다. 디코딩은 하지 않는다
    private static String uppercasePercentEncoding(String raw) {
        StringBuilder result = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            result.append(c);
            if (c == '%' && i + 2 < raw.length()) {
                result.append(Character.toUpperCase(raw.charAt(i + 1)));
                result.append(Character.toUpperCase(raw.charAt(i + 2)));
                i += 2;
            }
        }
        return result.toString();
    }

    private static boolean isDefaultPort(String scheme, int port) {
        return (scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443);
    }

    private static URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("주소 형식 오류", e);
        }
    }
}
