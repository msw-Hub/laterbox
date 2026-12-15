package com.laterbox.user.controller;

import com.laterbox.global.common.CommonResponse;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.security.ClientIpResolver;
import com.laterbox.global.security.LoginPort;
import com.laterbox.global.security.LoginSessionManager;
import com.laterbox.global.security.LoginUser;
import com.laterbox.user.domain.rule.PasswordRule;
import com.laterbox.user.dto.request.LoginRequest;
import com.laterbox.user.dto.request.SignupRequest;
import com.laterbox.user.dto.response.SignupResponse;
import com.laterbox.user.service.SignupService;
import com.laterbox.user.dto.response.MeResponse;
import com.laterbox.user.service.AuthService;
import com.laterbox.user.service.LoginLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;

/**
 * 로그인·데모 로그인·로그아웃·내 정보 API (docs/API.md 3.1).
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String PASSWORD_TOO_LONG_MESSAGE = "비밀번호는 72바이트 이하로 입력해 주세요. 한글은 한 글자가 3바이트입니다.";

    private final AuthService authService;
    private final LoginSessionManager loginSessionManager;
    private final LoginLimitService loginLimitService;
    private final ClientIpResolver clientIpResolver;
    private final SignupService signupService;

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
     * 검사 순서: 횟수 제한(429) → 입력 형식(400) → 자격 증명(401) → 계정 상태(403). 그래서 입력 검증 결과를 BindingResult로 받아 제한 확인 뒤에 판단한다.
     */
    @PostMapping("/login")
    public CommonResponse<MeResponse> login(@Valid @RequestBody LoginRequest request, BindingResult bindingResult,
                                            HttpServletRequest httpRequest, HttpServletResponse httpResponse)
            throws MethodArgumentNotValidException, NoSuchMethodException {
        // 1. 계정이나 IP가 막혀 있으면 입력과 상관없이 429로 끝낸다(SEC-02)
        String clientIp = clientIpResolver.resolve(httpRequest);
        loginLimitService.checkNotBlocked(clientIp, request.username());

        // 2. 입력 형식 오류는 @Valid가 바로 던지는 것과 같은 400 VALIDATION_ERROR로 응답한다
        if (bindingResult.hasErrors()) {
            MethodParameter parameter = new MethodParameter(AuthController.class.getMethod("login",
                    LoginRequest.class, BindingResult.class, HttpServletRequest.class, HttpServletResponse.class), 0);
            throw new MethodArgumentNotValidException(parameter, bindingResult);
        }

        // 3. 아이디·비밀번호·계정 상태를 확인한다. 실패하면 여기서 예외로 끝나 세션은 바뀌지 않는다
        LoginUser loginUser = authService.authenticate(request.username(), request.password(), clientIp);

        // 4. 세션 ID를 새로 발급하고 로그인 정보를 담는다. 세션은 이때 바로 DB에 쓰인다(flush-mode: immediate)
        loginSessionManager.login(loginUser, LoginPort.PUBLIC, httpRequest, httpResponse);

        // 5. 그사이 이용이 중지됐으면 방금 만든 세션을 지우고 403으로 끝낸다. 데모·관리자도 같은 검사를 거친다
        try {
            authService.checkStillApproved(loginUser.userId());
        } catch (BusinessException e) {
            loginSessionManager.logout(httpRequest, httpResponse);
            throw e;
        }

        // 6. 화면이 쓸 사용자 정보를 돌려준다
        return CommonResponse.of(authService.findMe(loginUser.userId()));
    }

    /**
     * 회원가입을 신청한다. 로그인 여부와 상관없이 받고, 신청해도 로그인되지 않는다(docs/API.md 6번).
     * 검사 순서: 가입 제한(429) → 입력 형식(400) → 아이디 중복(409). 입력 오류와 중복으로 실패한 신청도 횟수에 넣는다.
     */
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public CommonResponse<SignupResponse> signup(@Valid @RequestBody SignupRequest request, BindingResult bindingResult,
                                                 HttpServletRequest httpRequest)
            throws MethodArgumentNotValidException, NoSuchMethodException {
        // 1. IP가 막혔거나 승인 대기 인원이 다 찼으면 세지 않고 429로 끝낸다(SEC-10)
        String clientIp = clientIpResolver.resolve(httpRequest);
        signupService.checkAvailable(clientIp);

        // 2. 이번 신청을 센다. 뒤에서 실패해도 남는다
        signupService.recordAttempt(clientIp);

        // 3. 비밀번호가 BCrypt가 쓰는 72바이트를 넘으면 잘라 쓰지 않고 입력 오류로 돌려준다(SEC-01)
        if (request.password() != null && !PasswordRule.fitsBcrypt(request.password())) {
            bindingResult.rejectValue("password", "TooLong", PASSWORD_TOO_LONG_MESSAGE);
        }

        // 4. 입력 형식 오류는 @Valid가 바로 던지는 것과 같은 400 VALIDATION_ERROR로 응답한다
        if (bindingResult.hasErrors()) {
            MethodParameter parameter = new MethodParameter(AuthController.class.getMethod("signup",
                    SignupRequest.class, BindingResult.class, HttpServletRequest.class), 0);
            throw new MethodArgumentNotValidException(parameter, bindingResult);
        }

        // 5. 회원·승인 대기로 만든다. 세션은 만들지 않는다
        return CommonResponse.of(signupService.signup(request));
    }

    /** 데모 계정으로 바로 로그인한다. */
    @PostMapping("/demo")
    public CommonResponse<MeResponse> demo(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        LoginUser loginUser = authService.demoUser();
        loginSessionManager.login(loginUser, LoginPort.PUBLIC, httpRequest, httpResponse);
        return CommonResponse.of(authService.findMe(loginUser.userId()));
    }

    /** 지금 세션을 끝낸다. */
    @PostMapping("/logout")
    public CommonResponse<Void> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        loginSessionManager.logout(httpRequest, httpResponse);
        return CommonResponse.empty();
    }
}
