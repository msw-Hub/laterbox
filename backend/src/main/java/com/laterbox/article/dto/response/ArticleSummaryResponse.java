package com.laterbox.article.dto.response;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 글 요약(docs/API.md 7 저장 응답, 8 목록 항목). 태그는 AI 요약 기능(Task 067) 전이라 빈 목록이다.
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
        List<String> tags            // 키워드. 아직 없음
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /** 글 행 값으로 만든다. AI 요약이 끝났으면 AI, 아니면 대체 요약 종류다(docs/ERD.md). */
    public static ArticleSummaryResponse of(Long id, String title, String originalUrl, String source, Instant createdAt,
                                            boolean isRead, ExtractStatus extractStatus, SummaryStatus summaryStatus,
                                            FallbackType fallbackType) {
        String summaryType = fallbackType.name();
        if (summaryStatus == SummaryStatus.COMPLETED) {
            summaryType = "AI";
        }
        return new ArticleSummaryResponse(id, title, originalUrl, source, createdAt.atZone(SEOUL).toOffsetDateTime(),
                isRead, extractStatus, summaryStatus, summaryType, List.of());
    }
}
