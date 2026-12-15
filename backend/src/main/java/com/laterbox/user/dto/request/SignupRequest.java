package com.laterbox.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 신청(docs/API.md 6번, FR-14). 역할·상태 필드는 없으므로 요청에 담겨 와도 읽지 않는다.
 * 이름은 앞뒤 공백을 지운 뒤 검사하고, 비밀번호는 자르지 않는다. 72바이트 검사는 컨트롤러에서 한다(PasswordRule).
 */
public record SignupRequest(
        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
        String name,
        @NotNull(message = "아이디를 입력해 주세요.")
        @Pattern(regexp = "^[a-z0-9_-]{4,32}$", message = "아이디는 영문 소문자, 숫자, _, - 로 4~32자를 입력해 주세요.")
        String username,
        @NotNull(message = "비밀번호를 입력해 주세요.")
        @Size(min = 10, message = "비밀번호는 10자 이상 입력해 주세요.")
        String password
) {

    // 이름은 앞뒤 공백을 지운 값으로 검사하고 저장한다
    public SignupRequest {
        if (name != null) {
            name = name.strip();
        }
    }
}
