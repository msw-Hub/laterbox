package com.laterbox.article.dto.response;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.entity.ArticleContent;
import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 글 읽기 상세 (docs/API.md 9). 요약 3줄·태그·앞부분 기반 표시는 AI 요약이 끝난 글에만 있고, 그 밖에는 빈 값이다.
 */
public record ArticleDetailResponse(
        Long id,
        String title,
        String originalUrl,
        String source,
        String author,
        OffsetDateTime savedAt,      // 저장 시각(Asia/Seoul)
        boolean isRead,
        ExtractStatus extractStatus,
        SummaryStatus summaryStatus,
        String summaryType,          // AI, META_DESCRIPTION, EXCERPT, NONE
        boolean summaryPartial,      // 본문 앞부분 기반 AI 요약 여부
        List<String> summaryLines,   // AI 요약 3줄. AI 요약이 아니면 빈 목록
        String fallbackSummary,      // 대체 요약(일반 텍스트). 없으면 null
        List<String> tags,           // 키워드(position 순). AI 요약이 아니면 빈 목록
        String contentHtml,          // 정제 본문. 수집 전·실패 시 null
        boolean contentTruncated,    // 본문 상한으로 잘렸는지
        String contentSource         // AUTO(자동 수집), MANUAL(직접 넣은 본문). 본문이 없으면 null
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** content는 본문이 아직 없으면 null, summary는 저장된 AI 요약이 없으면 null이다. */
    public static ArticleDetailResponse from(Article article, ArticleContent content,
                                             ArticleSummaryRepository.StoredSummary summary, List<String> tags) {
        // 1. 요약이 끝났고 저장된 요약이 있으면 AI, 아니면 저장된 대체 요약 종류다(docs/ERD.md: AI는 저장하지 않고 계산)
        String summaryType = article.getFallbackType().name();
        boolean summaryPartial = false;
        List<String> summaryLines = List.of();
        List<String> summaryTags = List.of();
        if (article.getSummaryStatus() == SummaryStatus.COMPLETED && summary != null) {
            summaryType = "AI";
            summaryPartial = summary.partial();
            summaryLines = List.of(summary.line1(), summary.line2(), summary.line3());
            summaryTags = tags;
        }

        // 2. 본문에서 오는 값은 본문이 있을 때만 채운다
        String fallbackSummary = null;
        String contentHtml = null;
        boolean contentTruncated = false;
        String contentSource = null;
        if (content != null) {
            fallbackSummary = content.getFallbackSummary();
            contentHtml = content.getContentHtml();
            contentTruncated = content.isContentTruncated();
            contentSource = content.getContentSource().name();
        }
        return new ArticleDetailResponse(article.getId(), article.getTitle(), article.getOriginalUrl(),
                article.getSource(), article.getAuthor(), article.getCreatedAt().atZone(SEOUL).toOffsetDateTime(),
                article.isRead(), article.getExtractStatus(), article.getSummaryStatus(), summaryType,
                summaryPartial, summaryLines, fallbackSummary, summaryTags, contentHtml, contentTruncated, contentSource);
    }
}
