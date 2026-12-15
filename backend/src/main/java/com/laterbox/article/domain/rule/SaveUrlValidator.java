package com.laterbox.article.domain.rule;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 저장 요청 주소의 동기 검사(FR-02, SSRF-01, Task 035). 통과하면 정규화한 주소와 출처 호스트를 돌려준다.
 * 2단계는 스킴·포트·userinfo·길이만 본다. 차단 대역 IP 직접 표기 검사는 3단계 Task 046에서 붙인다(R-04 결정).
 * 어느 규칙에 걸렸는지는 응답에 내보내지 않고 로그용 설명에만 남긴다(API.md 7).
 */
public final class SaveUrlValidator {

    public static final int MAX_NORMALIZED_LENGTH = 2000; // 정규화한 주소 최대 길이(PRD 6.1)
    private static final int MAX_HOST_LENGTH = 255;       // articles.source 컬럼 길이

    private SaveUrlValidator() {
    }

    /** 검사를 통과한 주소. */
    public record ValidUrl(
            String normalizedUrl, // 중복 판정용 주소
            String source         // 출처 호스트(소문자)
    ) {
    }

    /**
     * 주소를 검사하고 정규화한다. 규칙에 맞지 않으면 400 INVALID_URL이다.
     */
    public static ValidUrl validate(String url) {
        // 1. 주소 모양인지 본다. 스킴과 호스트가 모두 있어야 한다
        URI uri = parse(url.strip());
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw invalid("스킴이나 호스트 없음");
        }

        // 2. 웹 페이지 주소만 받는다: http/https, 기본 포트, 아이디·비밀번호 없는 주소
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw invalid("허용하지 않는 스킴");
        }
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443) {
            throw invalid("허용하지 않는 포트");
        }
        if (uri.getRawUserInfo() != null) {
            throw invalid("주소에 사용자 정보 포함");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.length() > MAX_HOST_LENGTH) {
            throw invalid("호스트가 너무 김");
        }

        // 3. 정규화한 주소가 길이 상한을 넘으면 저장하지 않는다
        String normalized = UrlNormalizer.normalize(url);
        if (normalized.length() > MAX_NORMALIZED_LENGTH) {
            throw invalid("정규화한 주소가 " + MAX_NORMALIZED_LENGTH + "자 초과");
        }
        return new ValidUrl(normalized, host);
    }

    private static URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            throw new BusinessException(ErrorCode.INVALID_URL, "주소 형식 오류", e);
        }
    }

    private static BusinessException invalid(String reason) {
        return new BusinessException(ErrorCode.INVALID_URL, "저장 주소 거절: " + reason);
    }
}
