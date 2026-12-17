package com.laterbox.global.security;

import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.error.FieldBusinessException;
import com.laterbox.global.error.FieldErrorDetail;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * 본문 직접 넣기(PUT /api/articles/{id}/content) 요청 크기를 상한으로 막는다(docs/API.md 22번, 기본 8MB).
 * Tomcat에는 JSON 본문 상한 설정이 없어(form 전용 max-http-form-post-size만 있음) 직접 둔다.
 * 가장 먼저 도는 서블릿 필터로 등록해 FormContentFilter·Spring Security보다 앞에서 본문을 읽기 전에 센다.
 * 상한을 넘으면 400 VALIDATION_ERROR다(깨진 JSON과 달리 길이 오류이므로).
 */
public class RequestBodyLimitFilter extends OncePerRequestFilter {

    private static final String PATH_PATTERN = "/api/articles/*/content";
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final int MAX_CAUSE_DEPTH = 10; // 원인 예외를 따라갈 최대 깊이(순환 방지)

    private final long maxBytes;
    private final HandlerExceptionResolver exceptionResolver; // 거절 응답을 GlobalExceptionHandler 형식으로 쓰기 위해

    public RequestBodyLimitFilter(long maxBytes, HandlerExceptionResolver exceptionResolver) {
        this.maxBytes = maxBytes;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"PUT".equals(request.getMethod()) || !PATH_MATCHER.match(PATH_PATTERN, request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 길이를 미리 알리는 요청은 본문을 읽지 않고 거절한다
        if (request.getContentLengthLong() > maxBytes) {
            reject(request, response);
            return;
        }

        // 2. 길이를 알리지 않거나(chunked) 거짓으로 알린 요청은 읽는 바이트를 세다가 넘으면 끊는다
        try {
            chain.doFilter(new LimitedRequest(request, maxBytes), response);
        } catch (ServletException | IOException e) {
            // 3. form 형식은 필터가 본문을 읽다가 예외가 올라온다. 아직 응답 전이면 400으로 바꾼다
            if (hasTooLargeCause(e) && !response.isCommitted()) {
                reject(request, response);
                return;
            }
            throw e;
        }
    }

    // 400 VALIDATION_ERROR로 끝낸다
    private void reject(HttpServletRequest request, HttpServletResponse response) {
        exceptionResolver.resolveException(request, response, null,
                new FieldBusinessException(ErrorCode.VALIDATION_ERROR, "본문 넣기 요청이 크기 상한을 넘음",
                        new FieldErrorDetail("body", "요청이 너무 큽니다.")));
    }

    private boolean hasTooLargeCause(Throwable error) {
        Throwable cause = error;
        int depth = 0;
        while (cause != null && depth < MAX_CAUSE_DEPTH) {
            if (cause instanceof RequestBodyTooLargeException) {
                return true;
            }
            cause = cause.getCause();
            depth++;
        }
        return false;
    }

    // 읽은 바이트를 세는 요청. getInputStream과 getReader 둘 다 같은 세는 스트림을 거친다
    private static final class LimitedRequest extends HttpServletRequestWrapper {

        private final long maxBytes;
        private ServletInputStream stream;

        LimitedRequest(HttpServletRequest request, long maxBytes) {
            super(request);
            this.maxBytes = maxBytes;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new CountingStream(super.getInputStream(), maxBytes);
            }
            return stream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            if (encoding == null) {
                encoding = "UTF-8";
            }
            return new BufferedReader(new InputStreamReader(getInputStream(), encoding));
        }
    }

    // 상한을 넘겨 읽으면 RequestBodyTooLargeException을 던지는 스트림
    private static final class CountingStream extends ServletInputStream {

        private final ServletInputStream delegate;
        private final long maxBytes;
        private long count;

        CountingStream(ServletInputStream delegate, long maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value >= 0) {
                add(1);
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = delegate.read(buffer, offset, length);
            if (read > 0) {
                add(read);
            }
            return read;
        }

        private void add(long bytes) throws IOException {
            count += bytes;
            if (count > maxBytes) {
                throw new RequestBodyTooLargeException(maxBytes);
            }
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            delegate.setReadListener(readListener);
        }
    }
}
