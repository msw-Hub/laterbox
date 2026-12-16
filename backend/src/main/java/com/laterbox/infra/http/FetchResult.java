package com.laterbox.infra.http;

import java.nio.charset.Charset;

/**
 * 외부 URL 수집 결과. 리다이렉트를 따라간 마지막 주소와, 글자로 바꾸지 않은 HTML 본문 바이트다.
 * 본문을 여기서 글자로 바꾸지 않는 이유: 헤더에 문자 집합이 없는 EUC-KR 페이지를 UTF-8로 잘못 읽지 않도록,
 * 문서 안의 {@code <meta charset>}까지 보고 정하는 {@code Jsoup.parse(InputStream, charsetName, baseUri)}에 넘긴다(PRD SSRF-10).
 */
public record FetchResult(
        String finalUrl, // 리다이렉트를 따라간 마지막 주소
        byte[] body,     // 응답 본문(HTML) 바이트. 압축을 푼 뒤의 값이다
        Charset charset  // 응답 헤더의 문자 집합. 없거나 JVM이 모르는 이름이면 null
) {
}
