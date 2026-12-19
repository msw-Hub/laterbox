package com.laterbox.article.service.model;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;

import java.util.List;

/**
 * 데모 계정에 미리 넣는 예시 글 하나(PRD 2장 데모 데이터). 실제 수집 없이 이 값 그대로 저장한다.
 * 본문이 없는 글(수집 전·수집 실패)은 contentHtml이 null이고, AI 요약이 없는 글은 summaryLines·tags가 빈 목록이다.
 */
public record DemoArticle(
        String url,                   // 원문 주소. 예시 전용 도메인(*.example.com 등)만 쓴다
        String title,                 // 수집 전·실패면 null
        String author,                // 없으면 null
        ExtractStatus extractStatus,
        SummaryStatus summaryStatus,
        FallbackType fallbackType,    // 대체 요약 종류
        boolean read,                 // 읽음 여부
        int daysAgo,                  // 저장일을 오늘에서 며칠 전으로 둘지. 목록 순서를 정한다
        String contentHtml,           // 본문 HTML. 저장 전에 정제를 한 번 거친다
        String fallbackSummary,       // 대체 요약(일반 텍스트). 없으면 null
        List<String> summaryLines,    // AI 요약 3~5문장
        List<String> tags             // AI 태그 최대 5개
) {

    /** 본문 수집과 AI 요약이 모두 끝난 글. */
    public static DemoArticle summarized(String url, String title, String author, boolean read, int daysAgo,
                                         String contentHtml, List<String> summaryLines, List<String> tags) {
        return new DemoArticle(url, title, author, ExtractStatus.COMPLETED, SummaryStatus.COMPLETED, FallbackType.NONE,
                read, daysAgo, contentHtml, null, summaryLines, tags);
    }

    /** 본문 수집은 끝났고 AI 요약은 아직 없는 글(대기·진행 중·실패). 화면은 대체 요약을 보여 준다. */
    public static DemoArticle extracted(String url, String title, String author, SummaryStatus summaryStatus,
                                        FallbackType fallbackType, boolean read, int daysAgo, String contentHtml,
                                        String fallbackSummary) {
        return new DemoArticle(url, title, author, ExtractStatus.COMPLETED, summaryStatus, fallbackType,
                read, daysAgo, contentHtml, fallbackSummary, List.of(), List.of());
    }

    /** 본문이 없는 글(수집 대기·수집 중·수집 실패). 제목도 없어 화면은 주소를 보여 준다. */
    public static DemoArticle withoutContent(String url, ExtractStatus extractStatus, SummaryStatus summaryStatus,
                                             boolean read, int daysAgo) {
        return new DemoArticle(url, null, null, extractStatus, summaryStatus, FallbackType.NONE,
                read, daysAgo, null, null, List.of(), List.of());
    }
}
