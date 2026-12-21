package com.laterbox.global.security;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.server.RequestPath;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;

/**
 * 포트마다 받을 경로를 나눈다(PRD SEC-06, docs/API.md 1.1).
 * 공개 포트는 /internal/** 를, 관리 포트는 /internal/** 밖을 처리하지 않고 404 NOT_FOUND로 끝낸다.
 */
public class PortRoutingFilter extends OncePerRequestFilter {

    // 관리 경로. Spring MVC가 컨트롤러를 찾는 것과 같은 방식(세그먼트별로 디코딩)으로 비교해야
    // /%69nternal/jobs/status 같은 인코딩이나 끝 슬래시 없는 /internal 으로 이 검사를 피할 수 없다(PR #49 검수)
    private static final PathPattern ADMIN_PATHS = PathPatternParser.defaultInstance.parse("/internal/**");

    private final AdminPort adminPort;
    private final HandlerExceptionResolver exceptionResolver; // 거절 응답을 GlobalExceptionHandler 형식으로 쓰기 위해

    public PortRoutingFilter(AdminPort adminPort, HandlerExceptionResolver exceptionResolver) {
        this.adminPort = adminPort;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 경로를 해석한다. 인코딩이 깨진 경로는 판단할 수 없으므로 400으로 끝낸다
        RequestPath path;
        try {
            path = ServletRequestPathUtils.parse(request);
        } catch (IllegalArgumentException e) {
            exceptionResolver.resolveException(request, response, null,
                    new BusinessException(ErrorCode.INVALID_REQUEST, "경로 인코딩 오류"));
            return;
        }

        // 2. 경로가 관리 경로인지, 요청이 관리 포트로 들어왔는지 본다
        boolean adminPath = ADMIN_PATHS.matches(path.pathWithinApplication());
        boolean adminRequest = adminPort.isAdminRequest(request);

        // 3. 포트와 경로가 맞지 않으면 없는 주소와 같은 404로 끝낸다. 관리 경로가 있다는 것도 드러나지 않는다
        if (adminPath != adminRequest) {
            exceptionResolver.resolveException(request, response, null,
                    new BusinessException(ErrorCode.NOT_FOUND, "포트와 경로가 맞지 않음"));
            return;
        }

        // 4. 맞으면 다음 단계(세션, 보안)로 넘긴다
        chain.doFilter(request, response);
    }
}
