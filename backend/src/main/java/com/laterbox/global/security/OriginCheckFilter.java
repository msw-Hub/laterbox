package com.laterbox.global.security;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * 변경 요청(POST·PUT·PATCH·DELETE)의 Origin 헤더가 허용 출처인지 본다. CSRF 토큰 검사와 함께 쓴다(PRD SEC-04).
 * Origin이 없는 변경 요청도 거절한다. 요즘 브라우저는 같은 주소로 보내는 POST에도 Origin을 붙이기 때문이다.
 */
public class OriginCheckFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final Set<String> allowedOrigins;
    private final HandlerExceptionResolver exceptionResolver; // 거절 응답을 GlobalExceptionHandler 형식으로 쓰기 위해

    public OriginCheckFilter(List<String> allowedOrigins, HandlerExceptionResolver exceptionResolver) {
        this.allowedOrigins = Set.copyOf(allowedOrigins);
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 읽기 요청은 검사하지 않는다
        if (SAFE_METHODS.contains(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        // 2. 허용 출처가 아니면 403 CSRF_INVALID로 끝낸다
        String origin = request.getHeader("Origin");
        if (origin == null || !allowedOrigins.contains(origin)) {
            exceptionResolver.resolveException(request, response, null,
                    new BusinessException(ErrorCode.CSRF_INVALID, "허용되지 않은 Origin"));
            return;
        }

        // 3. 통과하면 다음 단계(CSRF 토큰 검사)로 넘긴다
        chain.doFilter(request, response);
    }
}
