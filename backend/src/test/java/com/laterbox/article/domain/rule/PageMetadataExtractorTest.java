package com.laterbox.article.domain.rule;

import com.laterbox.infra.http.FetchResult;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 제목·작성자 고르기(PRD FR-03, Task 055). 막는 사고: 제목 우선순위가 뒤바뀌는 것, 헤더에 문자 집합이 없는
 * EUC-KR 페이지의 한글이 깨져 저장되는 것, 제목이 없는 페이지가 실패로 처리되는 것.
 */
class PageMetadataExtractorTest {

    // 파일, 기대 제목, 기대 작성자(비어 있으면 null)
    @ParameterizedTest
    @CsvSource(value = {
            "og-title.html,OG 제목,김작성",       // og:title이 title·h1보다 먼저, 작성자는 name=author
            "title-only.html,타이틀 제목,이작성", // title만 있으면 title, 작성자는 article:author
            "h1-only.html,첫 제목,",             // h1만 있으면 첫 h1(공백은 정리)
            "no-title.html,,"                    // 공백뿐인 og:title·title은 없는 것으로 보고 null
    })
    void 제목과_작성자를_정한_순서로_고른다(String file, String title, String author) throws IOException {
        // given
        FetchResult result = new FetchResult("https://example.com/a", read(file), null);

        // when
        Document document = PageMetadataExtractor.parse(result);

        // then
        assertThat(PageMetadataExtractor.title(document)).isEqualTo(title);
        assertThat(PageMetadataExtractor.author(document)).isEqualTo(author);
    }

    @Test
    void 헤더에_문자_집합이_없어도_meta로_EUC_KR_한글이_깨지지_않는다() throws IOException {
        // given: 바이트는 EUC-KR, 헤더 charset은 null
        FetchResult result = new FetchResult("https://example.com/a", read("euckr-meta.html"), null);

        // when
        Document document = PageMetadataExtractor.parse(result);

        // then
        assertThat(PageMetadataExtractor.title(document)).isEqualTo("한글 제목입니다");
        assertThat(PageMetadataExtractor.author(document)).isEqualTo("홍길동");
    }

    @Test
    void 헤더_문자_집합이_있으면_그_이름으로_읽는다() throws IOException {
        // given: meta가 없는 EUC-KR 바이트에 헤더 charset만 있다
        byte[] body = "<html><head><title>헤더로 읽는 제목</title></head></html>".getBytes(Charset.forName("EUC-KR"));
        FetchResult result = new FetchResult("https://example.com/a", body, Charset.forName("EUC-KR"));

        // when
        Document document = PageMetadataExtractor.parse(result);

        // then
        assertThat(PageMetadataExtractor.title(document)).isEqualTo("헤더로 읽는 제목");
    }

    private static byte[] read(String file) throws IOException {
        // 작업 폴더와 상관없이 읽히도록 클래스패스에서 읽는다
        try (InputStream in = PageMetadataExtractorTest.class.getResourceAsStream("/html/" + file)) {
            if (in == null) {
                throw new IOException("테스트 HTML이 없다: " + file);
            }
            return in.readAllBytes();
        }
    }
}
