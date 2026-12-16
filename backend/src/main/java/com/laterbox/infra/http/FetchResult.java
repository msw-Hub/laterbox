package com.laterbox.infra.http;

/**
 * 외부 URL 수집 결과. 리다이렉트를 따라간 마지막 주소와 HTML 본문이다.
 */
public record FetchResult(
        String finalUrl, // 리다이렉트를 따라간 마지막 주소
        String body      // 응답 본문(HTML)
) {
}
