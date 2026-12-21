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
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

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
    private final Duration publicTimeout; // 공개 포트 세션 유지 시간(spring.session.timeout, 7일)
    private final Duration adminTimeout;  // 관리 포트 세션 유지 시간(30분)

    public LoginSessionManager(SecurityContextRepository securityContextRepository,
                               CsrfTokenRepository csrfTokenRepository,
                               @Value("${spring.session.timeout}") Duration publicTimeout,
                               AdminPortProperties adminPortProperties) {
        this.securityContextRepository = securityContextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
        this.publicTimeout = publicTimeout;
        this.adminTimeout = adminPortProperties.sessionTimeout();
    }

    /**
     * 확인을 마친 사용자를 로그인시킨다. 이미 세션이 있으면 ID를 새로 발급한다(SEC-03, 세션 고정 공격 방지).
     * 어느 포트에서 로그인했는지와 그 포트의 유지 시간을 세션에 적는다(SEC-06, SEC-03).
     */
    public void login(LoginUser loginUser, LoginPort loginPort, HttpServletRequest request, HttpServletResponse response) {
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

        // 4. 로그인한 포트와 유지 시간을 적는다. 같은 세션으로 다른 포트에서 다시 로그인하면 둘 다 새 값으로 바뀐다
        HttpSession session = request.getSession();
        session.setAttribute(LoginPort.SESSION_ATTRIBUTE, loginPort);
        Duration timeout = publicTimeout;
        if (loginPort == LoginPort.ADMIN) {
            timeout = adminTimeout;
        }
        session.setMaxInactiveInterval((int) timeout.toSeconds());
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
