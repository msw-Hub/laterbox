package com.laterbox.user.controller;

import com.laterbox.global.common.CommonResponse;
import com.laterbox.global.security.LoginSessionManager;
import com.laterbox.global.security.LoginUser;
import com.laterbox.user.dto.request.LoginRequest;
import com.laterbox.user.dto.response.MeResponse;
import com.laterbox.user.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인·데모 로그인·로그아웃·내 정보 API (docs/API.md 3.1).
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final LoginSessionManager loginSessionManager;

    /**
     * CSRF 토큰을 꺼내 XSRF-TOKEN 쿠키가 내려가게 한다. 토큰은 쓰일 때까지 만들지 않기 때문이다.
     */
    @GetMapping("/csrf")
    public CommonResponse<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return CommonResponse.empty();
    }

    /** 로그인한 사용자 정보를 돌려준다. */
    @GetMapping("/me")
    public CommonResponse<MeResponse> me(@AuthenticationPrincipal LoginUser loginUser) {
        return CommonResponse.of(authService.findMe(loginUser.userId()));
    }

    /**
     * 아이디와 비밀번호로 로그인한다. 실패하면 기존 세션을 그대로 둔다(docs/API.md 1.5).
     */
    @PostMapping("/login")
    public CommonResponse<MeResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // 1. 아이디·비밀번호·계정 상태를 확인한다. 실패하면 여기서 예외로 끝나 세션은 바뀌지 않는다
        LoginUser loginUser = authService.authenticate(request.username(), request.password());

        // 2. 세션 ID를 새로 발급하고 로그인 정보를 담는다
        loginSessionManager.login(loginUser, httpRequest, httpResponse);

        // 3. 화면이 쓸 사용자 정보를 돌려준다
        return CommonResponse.of(authService.findMe(loginUser.userId()));
    }

    /** 데모 계정으로 바로 로그인한다. */
    @PostMapping("/demo")
    public CommonResponse<MeResponse> demo(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        LoginUser loginUser = authService.demoUser();
        loginSessionManager.login(loginUser, httpRequest, httpResponse);
        return CommonResponse.of(authService.findMe(loginUser.userId()));
    }

    /** 지금 세션을 끝낸다. */
    @PostMapping("/logout")
    public CommonResponse<Void> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        loginSessionManager.logout(httpRequest, httpResponse);
        return CommonResponse.empty();
    }
}
