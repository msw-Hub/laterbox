package com.laterbox.article.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 본문 직접 넣기 요청(docs/API.md 22번). 길이는 문자열 길이(UTF-16 단위) 기준이다.
 * title은 앞뒤 공백을 지운 뒤 500자를 서비스에서 확인한다(지우면 500자인 값이 400이 되지 않게).
 */
public record ManualContentRequest(
        @NotBlank(message = "본문을 입력해 주세요.")
        @Size(max = ManualContentRequest.MAX_INPUT_LENGTH, message = "본문은 1,000,000자 이하로 입력해 주세요.")
        String text,
        @Size(max = ManualContentRequest.MAX_INPUT_LENGTH, message = "서식은 1,000,000자 이하여야 합니다.")
        String html,
        String title
) {
    public static final int MAX_INPUT_LENGTH = 1_000_000; // text·html 입력 상한(PRD 6.2)
    public static final int MAX_TITLE_LENGTH = 500;       // title 상한
}
