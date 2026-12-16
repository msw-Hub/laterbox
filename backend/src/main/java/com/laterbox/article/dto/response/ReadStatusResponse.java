package com.laterbox.article.dto.response;

/**
 * 읽음 상태 변경 응답(docs/API.md 3.2의 10번).
 */
public record ReadStatusResponse(
        Long id,
        boolean isRead
) {
}
