package com.laterbox.management.controller;

import com.laterbox.global.common.CommonResponse;
import com.laterbox.global.security.LoginPort;
import com.laterbox.global.security.LoginSessionManager;
import com.laterbox.global.security.LoginUser;
import com.laterbox.user.dto.request.LoginRequest;
import com.laterbox.user.dto.response.AdminMeResponse;
import com.laterbox.user.service.AuthService;
import com.laterbox.user.service.LoginLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리 포트 인증 API (docs/API.md 4장 17~19). 공개 포트의 로그인과 이어지지 않아 여기서 따로 로그인한다(SEC-06).
 */
@RestController
@RequestMapping("/internal/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AuthService authService;
    private final LoginSessionManager loginSessionManager;
    private final LoginLimitService loginLimitService;

    /** 관리 포트용 CSRF 토큰 쿠키를 발급한다. 토큰을 한 번 읽어야 쿠키가 내려간다. */
    @GetMapping("/csrf")
    public CommonResponse<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return CommonResponse.empty();
    }

    /** 관리자 계정으로 관리 포트 세션을 만든다. 유지 시간은 마지막 사용 뒤 30분이다(SEC-03). */
    @PostMapping("/login")
    public CommonResponse<AdminMeResponse> login(@Valid @RequestBody LoginRequest request, BindingResult bindingResult,
                                                 HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws MethodArgumentNotValidException, NoSuchMethodException {
        // 1. 이 포트는 cloudflared 경로가 아니므로 CF-Connecting-IP를 믿지 않고 연결 주소를 쓴다(docs/API.md 18)
        String clientIp = httpRequest.getRemoteAddr();
        loginLimitService.checkNotBlocked(clientIp, request.username());

        // 2. 입력 형식 오류는 @Valid가 바로 던지는 것과 같은 400 VALIDATION_ERROR로 응답한다
        if (bindingResult.hasErrors()) {
            MethodParameter parameter = new MethodParameter(AdminAuthController.class.getMethod("login",
                    LoginRequest.class, BindingResult.class, HttpServletRequest.class, HttpServletResponse.class), 0);
            throw new MethodArgumentNotValidException(parameter, bindingResult);
        }

        // 3. 관리자만 통과한다. 다른 계정은 로그인 실패와 같은 응답이다
        LoginUser loginUser = authService.authenticateAdmin(request.username(), request.password(), clientIp);

        // 4. 세션 ID를 새로 발급하고 관리 포트 세션으로 표시한다
        loginSessionManager.login(loginUser, LoginPort.ADMIN, httpRequest, httpResponse);
        return CommonResponse.of(authService.findAdminMe(loginUser.userId()));
    }

    /** 관리 포트 세션을 끝낸다. */
    @PostMapping("/logout")
    public CommonResponse<Void> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        loginSessionManager.logout(httpRequest, httpResponse);
        return CommonResponse.empty();
    }
}
