package com.laterbox.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.CookieSerializer.CookieValue;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 살아 있는 세션으로 요청이 오면 세션 쿠키를 다시 내려보내 쿠키 수명(Max-Age)을 그때부터 다시 센다.
 * 왜 필요한가: Spring Session은 세션 ID가 바뀔 때만 쿠키를 쓴다(4.2.0 SessionRepositoryFilter.commitSession 확인).
 * 그대로 두면 서버의 세션은 "마지막 사용 뒤 7일"인데 브라우저 쿠키는 "로그인 뒤 7일"에 사라진다(PRD SEC-03, docs/TECH.md 2절 7항).
 */
public class SessionCookieRefreshFilter extends OncePerRequestFilter {

    private final CookieSerializer cookieSerializer;

    public SessionCookieRefreshFilter(CookieSerializer cookieSerializer) {
        this.cookieSerializer = cookieSerializer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 쿠키로 찾은 세션이 살아 있을 때만 쿠키를 다시 쓴다. 새 세션을 만들지 않는다
        HttpSession session = request.getSession(false);
        if (session != null && request.isRequestedSessionIdValid()) {
            cookieSerializer.writeCookieValue(new CookieValue(request, response, session.getId()));
        }

        // 2. 응답이 확정되기 전에 쿠키를 썼으므로 나머지 처리를 이어 간다.
        //    이번 요청에서 로그인·로그아웃으로 세션이 바뀌면 Spring Session이 뒤에 쓴 쿠키가 이긴다
        chain.doFilter(request, response);
    }
}
