package com.laterbox.article.dto.response;

import java.util.List;

/**
 * 글 목록 응답(docs/API.md 1.4, 3.2의 8번).
 */
public record ArticleListResponse(
        List<ArticleSummaryResponse> items,
        int page,
        int size,
        long totalElements,            // 검색·필터를 적용한 글 수
        long unfilteredTotalElements,  // 검색·필터 없이 센 내 전체 글 수
        long totalPages,
        boolean hasNext,
        boolean hasPrevious
) {

    /**
     * 페이지 값을 계산해 만든다. 예: 글 25개, size 20 → totalPages 2. page 0이면 hasNext true, page 1이면 hasPrevious true.
     * 글이 0개면 totalPages 0이고 hasNext false다.
     */
    public static ArticleListResponse of(List<ArticleSummaryResponse> items, int page, int size,
                                         long totalElements, long unfilteredTotalElements) {
        // 1. 올림 나눗셈. 0개일 때 (0 - 1) / size + 1 = 1이 되지 않게 분기한다
        long totalPages = 0;
        if (totalElements > 0) {
            totalPages = (totalElements - 1) / size + 1;
        }

        // 2. page가 int 최댓값이어도 page + 1이 넘치지 않게 long으로 센다
        boolean hasNext = (long) page + 1 < totalPages;
        boolean hasPrevious = page > 0;
        return new ArticleListResponse(items, page, size, totalElements, unfilteredTotalElements, totalPages,
                hasNext, hasPrevious);
    }
}
