package com.laterbox.article.dto.response;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.SummaryStatus;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 글 읽기 상세 (docs/API.md 9). 1단계 골격이라 요약·태그·본문은 아직 없어 빈 값으로 둔다.
 * 본문과 대체 요약은 Task 057·061 이후, AI 요약과 태그는 Task 067 이후 채운다.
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
        List<String> summaryLines,   // AI 요약 3줄. 아직 없음
        String fallbackSummary,      // 대체 요약. 아직 없음
        List<String> tags,           // 키워드. 아직 없음
        String contentHtml,          // 정제 본문. 아직 없음
        boolean contentTruncated     // 본문 상한으로 잘렸는지
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static ArticleDetailResponse from(Article article) {
        // AI 요약이 끝났으면 AI, 아니면 저장된 대체 요약 종류다(docs/ERD.md: AI는 저장하지 않고 계산)
        String summaryType = article.getFallbackType().name();
        if (article.getSummaryStatus() == SummaryStatus.COMPLETED) {
            summaryType = "AI";
        }
        return new ArticleDetailResponse(article.getId(), article.getTitle(), article.getOriginalUrl(),
                article.getSource(), article.getAuthor(), article.getCreatedAt().atZone(SEOUL).toOffsetDateTime(),
                article.isRead(), article.getExtractStatus(), article.getSummaryStatus(), summaryType,
                false, List.of(), null, List.of(), null, false);
    }
}
