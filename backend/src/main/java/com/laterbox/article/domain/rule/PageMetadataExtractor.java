package com.laterbox.article.domain.rule;

import com.laterbox.infra.http.FetchResult;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * 수집한 HTML 바이트를 파싱해 제목·작성자를 고른다(PRD FR-03, Task 055). 스프링·DB 없이 입력만으로 결과가 정해진다.
 * 파싱은 {@code Jsoup.parse(InputStream, charsetName, baseUri)}로만 한다. 헤더에 문자 집합이 없는 EUC-KR 페이지도
 * 문서 안의 {@code <meta charset>}으로 읽히게 하기 위해서다(PRD SSRF-10). Jsoup이 직접 주소에 접속하는 방식은 쓰지 않는다(PRD 5.2).
 */
public final class PageMetadataExtractor {

    private static final int MAX_METADATA_LENGTH = 500; // 제목·작성자 최대 글자 수(비정상으로 긴 값 방지)

    private PageMetadataExtractor() {
    }

    /**
     * 바이트를 문서로 파싱한다. 헤더 문자 집합이 있으면 그 이름, 없으면 null을 넘겨 Jsoup이 BOM·meta로 정하게 한다.
     * 예: EUC-KR 바이트 + {@code <meta charset="euc-kr">} + 헤더 없음 → 한글이 깨지지 않은 문서.
     */
    public static Document parse(FetchResult result) throws IOException {
        String charsetName = null;
        if (result.charset() != null) {
            charsetName = result.charset().name();
        }
        return Jsoup.parse(new ByteArrayInputStream(result.body()), charsetName, result.finalUrl());
    }

    /** 제목: og:title → title → 첫 h1 순서로 처음 값이 있는 것. 모두 없으면 null(실패로 보지 않는다). */
    public static String title(Document document) {
        // 1. og:title
        String value = metaContent(document, "meta[property=og:title]");
        // 2. <title>
        if (value == null) {
            value = clean(document.title());
        }
        // 3. 첫 h1
        if (value == null) {
            Element h1 = document.selectFirst("h1");
            if (h1 != null) {
                value = clean(h1.text());
            }
        }
        return value;
    }

    /** 작성자: meta name=author → meta property=article:author. 없으면 null. */
    public static String author(Document document) {
        String value = metaContent(document, "meta[name=author]");
        if (value == null) {
            value = metaContent(document, "meta[property=article:author]");
        }
        return value;
    }

    // 선택한 meta의 content 속성을 다듬어 돌려준다. 없거나 비어 있으면 null
    private static String metaContent(Document document, String cssQuery) {
        Element element = document.selectFirst(cssQuery);
        if (element == null) {
            return null;
        }
        return clean(element.attr("content"));
    }

    // 앞뒤 공백을 지우고 비면 null, 너무 길면 자른다
    private static String clean(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_METADATA_LENGTH) {
            return trimmed.substring(0, MAX_METADATA_LENGTH);
        }
        return trimmed;
    }
}
