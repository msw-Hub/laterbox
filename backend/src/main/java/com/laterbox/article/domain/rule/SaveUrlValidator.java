package com.laterbox.article.domain.rule;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.infra.http.AddressClassifier;
import com.laterbox.infra.http.TargetUrlPolicy;
import com.laterbox.infra.http.TargetUrlPolicy.HostVerdict;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * 저장 요청 주소의 동기 검사(FR-02, SSRF-01, Task 035). 통과하면 정규화한 주소와 출처 호스트를 돌려준다.
 * 스킴·포트 짝, userinfo, 호스트(차단 대역 IP 직접 표기, 표준이 아닌 IP 표기, localhost), 길이를 본다(Task 046에서 호스트 검사 연결, R-04 결정).
 * 도메인 이름이 가리키는 주소는 여기서 묻지 않고 수집 단계의 DNS 검사(Task 047)가 본다(FR-03).
 * 어느 규칙에 걸렸는지는 응답에 내보내지 않고 로그용 설명에만 남긴다(API.md 7).
 */
public final class SaveUrlValidator {

    public static final int MAX_NORMALIZED_LENGTH = 2000; // 정규화한 주소 최대 길이(PRD 6.1)
    private static final int MAX_HOST_LENGTH = 255;       // articles.source 컬럼 길이
    private static final AddressClassifier CLASSIFIER = new AddressClassifier(); // 저장 검사는 테스트용 분류기로 바꿔 끼우지 않는다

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

        // 2. 웹 페이지 주소만 받는다: http는 80, https는 443(결정 D4), 아이디·비밀번호 없는 주소
        if (!TargetUrlPolicy.isAllowedSchemeAndPort(uri.getScheme(), uri.getPort())) {
            throw invalid("허용하지 않는 스킴·포트");
        }
        if (uri.getRawUserInfo() != null) {
            throw invalid("주소에 사용자 정보 포함");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.length() > MAX_HOST_LENGTH) {
            throw invalid("호스트가 너무 김");
        }
        // 3. 호스트가 IP 표기면 여기서 판정한다. OkHttp는 IP 호스트에 DNS 검사를 거치지 않기 때문이다(SSRF-03)
        HostVerdict verdict = TargetUrlPolicy.checkHost(uri.getHost(), CLASSIFIER);
        if (verdict == HostVerdict.BLOCKED || verdict == HostVerdict.MALFORMED) {
            throw invalid("호스트 검사: " + verdict);
        }
        // 4. 정규화한 주소가 길이 상한을 넘으면 저장하지 않는다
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
