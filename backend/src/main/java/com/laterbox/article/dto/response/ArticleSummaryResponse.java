package com.laterbox.article.dto.response;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 글 요약(docs/API.md 7 저장 응답, 8 목록 항목). 태그는 AI 요약이 끝난 글에만 있다(Task 067).
 */
public record ArticleSummaryResponse(
        Long id,
        String title,                // 수집 전에는 null
        String originalUrl,
        String source,
        OffsetDateTime savedAt,      // 저장 시각(Asia/Seoul)
        boolean isRead,
        ExtractStatus extractStatus,
        SummaryStatus summaryStatus,
        String summaryType,          // AI, META_DESCRIPTION, EXCERPT, NONE
        List<String> tags            // 키워드(position 순). summaryType이 AI가 아니면 빈 목록
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /**
     * 글 행 값으로 만든다. AI 요약이 끝났고 요약 행이 있으면 AI, 아니면 대체 요약 종류다(docs/ERD.md).
     * 태그는 빈 목록이며, AI인 글은 부르는 쪽이 withTags로 채운다.
     */
    public static ArticleSummaryResponse of(Long id, String title, String originalUrl, String source, Instant createdAt,
                                            boolean isRead, ExtractStatus extractStatus, SummaryStatus summaryStatus,
                                            FallbackType fallbackType, boolean hasSummary) {
        String summaryType = fallbackType.name();
        if (summaryStatus == SummaryStatus.COMPLETED && hasSummary) {
            summaryType = "AI";
        }
        return new ArticleSummaryResponse(id, title, originalUrl, source, createdAt.atZone(SEOUL).toOffsetDateTime(),
                isRead, extractStatus, summaryStatus, summaryType, List.of());
    }

    /** AI 요약이 보이는 글인지다. 태그를 읽을 대상을 고를 때 쓴다. */
    public boolean hasAiSummary() {
        return "AI".equals(summaryType);
    }

    /** 태그만 바꾼 새 값을 돌려준다. */
    public ArticleSummaryResponse withTags(List<String> newTags) {
        return new ArticleSummaryResponse(id, title, originalUrl, source, savedAt, isRead, extractStatus,
                summaryStatus, summaryType, newTags);
    }
}
