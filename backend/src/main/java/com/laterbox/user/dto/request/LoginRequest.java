package com.laterbox.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/**
 * 로그인 요청. 비밀번호는 앞뒤 공백을 자르지 않고 그대로 비교한다(docs/API.md 3.1).
 */
public record LoginRequest(
        @NotBlank(message = "아이디를 입력해 주세요.")
        String username,
        @NotEmpty(message = "비밀번호를 입력해 주세요.")
        String password
) {
}
