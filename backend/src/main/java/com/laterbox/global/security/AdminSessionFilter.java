package com.laterbox.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 관리 포트에서, 관리 포트에서 로그인하지 않은 세션은 로그인하지 않은 것으로 본다(PRD SEC-06, docs/API.md 1.5의 401).
 * 왜 필요한가: 두 포트가 세션 저장소를 함께 써서, 공개 포트에서 만든 세션 번호를 관리 포트에 보내면 그 세션이 그대로 읽힌다.
 */
public class AdminSessionFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 세션에 관리 포트 로그인 표시가 없으면 이번 요청에서만 로그인 정보를 비운다. 세션 자체는 건드리지 않는다
        HttpSession session = request.getSession(false);
        Object loginPort = null;
        if (session != null) {
            loginPort = session.getAttribute(LoginPort.SESSION_ATTRIBUTE);
        }
        if (loginPort != LoginPort.ADMIN) {
            SecurityContextHolder.clearContext();
        }

        // 2. 그다음 권한 검사가 로그인 여부를 판단한다(로그인 안 됨이면 401)
        chain.doFilter(request, response);
    }
}
