package com.laterbox.article.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * URL 저장 요청(docs/API.md 7). 형식 검사는 SaveUrlValidator가 한다.
 */
public record SaveArticleRequest(
        @NotBlank(message = "저장할 주소를 입력해 주세요.")
        String url // 저장할 웹 페이지 주소
) {
}
