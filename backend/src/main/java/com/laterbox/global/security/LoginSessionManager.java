package com.laterbox.global.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 로그인한 사용자를 세션에 담고, 로그아웃 때 세션을 지운다.
 * 로그인을 보안 필터가 아니라 컨트롤러에서 하므로, 필터가 해 주던 세션 ID 재발급과 CSRF 토큰 교체를 여기서 직접 한다(Spring Security 문서 "Storing the Authentication manually").
 */
@Component
public class LoginSessionManager {

    private final SecurityContextRepository securityContextRepository;
    private final CsrfTokenRepository csrfTokenRepository;
    private final SecurityContextHolderStrategy holderStrategy = SecurityContextHolder.getContextHolderStrategy();
    private final ChangeSessionIdAuthenticationStrategy sessionIdStrategy = new ChangeSessionIdAuthenticationStrategy();

    public LoginSessionManager(SecurityContextRepository securityContextRepository,
                               CsrfTokenRepository csrfTokenRepository) {
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    /**
     * 확인을 마친 사용자를 로그인시킨다. 이미 세션이 있으면 ID를 새로 발급한다(SEC-03, 세션 고정 공격 방지).
     */
    public void login(LoginUser loginUser, HttpServletRequest request, HttpServletResponse response) {
        // 1. 역할을 권한으로 담은 인증 정보를 만든다
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(loginUser, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + loginUser.role().name())));

        // 2. 이전 세션이 있으면 세션 ID를 바꾸고, 로그인 전 CSRF 토큰을 버린다
        sessionIdStrategy.onAuthentication(authentication, request, response);
        new CsrfAuthenticationStrategy(csrfTokenRepository).onAuthentication(authentication, request, response);

        // 3. 인증 정보를 세션에 저장한다. 세션이 없으면 여기서 새로 만든다
        SecurityContext context = holderStrategy.createEmptyContext();
        context.setAuthentication(authentication);
        holderStrategy.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

    /**
     * 지금 세션을 없애고 CSRF 토큰도 버린다(SEC-03). 세션 쿠키는 Spring Session이 만료시킨다.
     */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = holderStrategy.getContext().getAuthentication();
        new CsrfLogoutHandler(csrfTokenRepository).logout(request, response, authentication);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
    }
}
