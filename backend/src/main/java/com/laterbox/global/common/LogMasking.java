package com.laterbox.global.common;

/**
 * 로그에 남길 값을 가린다(PRD SEC-08). 비밀번호·세션·토큰·본문은 애초에 로그에 넘기지 않고, URL은 이 도구를 거쳐 남긴다.
 */
public final class LogMasking {

    private static final String MASK = "***";

    private LogMasking() {
    }

    /**
     * URL의 쿼리스트링, 주소 속 인증 정보, # 뒤 조각을 가린다. 쿼리에는 토큰이, 인증 정보에는 비밀번호가 들어 있을 수 있다.
     * 예: https://user:pw@example.com/a?token=x#top → https://***@example.com/a?***
     */
    public static String maskUrl(String url) {
        // 1. 값이 없으면 그대로 둔다
        if (url == null || url.isEmpty()) {
            return url;
        }

        // 2. # 뒤 조각은 버린다
        String masked = url;
        int fragmentStart = masked.indexOf('#');
        if (fragmentStart >= 0) {
            masked = masked.substring(0, fragmentStart);
        }

        // 3. 쿼리스트링은 있었다는 것만 남기고 값을 가린다
        String querySuffix = "";
        int queryStart = masked.indexOf('?');
        if (queryStart >= 0) {
            masked = masked.substring(0, queryStart);
            querySuffix = "?" + MASK;
        }

        // 4. scheme://사용자:비밀번호@주소 의 인증 정보를 가린다 secret-scan:allow
        //    스킴이 없는 //사용자:비밀번호@주소(리다이렉트 Location 등)도 같은 방식으로 가린다
        int authorityStart = -1;
        int schemeEnd = masked.indexOf("://");
        if (schemeEnd >= 0) {
            authorityStart = schemeEnd + 3;
        } else if (masked.startsWith("//")) {
            authorityStart = 2;
        }
        if (authorityStart >= 0) {
            int authorityEnd = masked.indexOf('/', authorityStart);
            if (authorityEnd < 0) {
                authorityEnd = masked.length();
            }
            int at = masked.lastIndexOf('@', authorityEnd - 1);
            if (at >= authorityStart) {
                masked = masked.substring(0, authorityStart) + MASK + masked.substring(at);
            }
        }
        return masked + querySuffix;
    }
}
