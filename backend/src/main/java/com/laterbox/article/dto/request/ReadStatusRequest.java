package com.laterbox.article.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * 읽음 상태 변경 요청(docs/API.md 3.2의 10번).
 */
public record ReadStatusRequest(
        @NotNull(message = "읽음 여부를 보내 주세요.") Boolean isRead
) {
}
