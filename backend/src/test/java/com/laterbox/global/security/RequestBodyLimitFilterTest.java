package com.laterbox.global.security;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 본문 직접 넣기 요청 크기 상한(docs/API.md 22번, 8MB). 막는 사고: 큰 요청을 끝까지 읽어 메모리를 쓰는 것,
 * 길이를 알리지 않는 요청(chunked)이나 form 형식으로 상한을 피하는 것, 정확히 상한인 정상 요청이 막히는 것.
 */
class RequestBodyLimitFilterTest {

    private static final long EIGHT_MB = 8L * 1024 * 1024;
    private static final String PATH = "/api/articles/42/content";

    private final List<Exception> resolved = new ArrayList<>();
    private final HandlerExceptionResolver resolver = new HandlerExceptionResolver() {
        @Override
        public ModelAndView resolveException(jakarta.servlet.http.HttpServletRequest request,
                                             jakarta.servlet.http.HttpServletResponse response, Object handler,
                                             Exception ex) {
            resolved.add(ex);
            return new ModelAndView();
        }
    };

    private MockHttpServletRequest put(byte[] body, boolean declareLength, String contentType) {
        MockHttpServletRequest request = new MockHttpServletRequest("PUT", PATH) {
            @Override
            public long getContentLengthLong() {
                if (declareLength) {
                    return super.getContentLengthLong();
                }
                return -1; // chunked: 길이를 알리지 않는다
            }
        };
        request.setContent(body);
        request.setContentType(contentType);
        return request;
    }

    // 체인이 본문을 끝까지 읽은 바이트 수를 기록한다
    private AtomicLong readAll(RequestBodyLimitFilter filter, MockHttpServletRequest request,
                               MockHttpServletResponse response) throws Exception {
        AtomicLong read = new AtomicLong();
        filter.doFilter(request, response, (req, res) -> {
            read.set(req.getInputStream().readAllBytes().length);
        });
        return read;
    }

    @Test
    void 정확히_8MB는_통과하고_한_바이트라도_넘으면_길이를_알린_요청은_읽지_않고_거절한다() throws Exception {
        // given
        RequestBodyLimitFilter filter = new RequestBodyLimitFilter(EIGHT_MB, resolver);

        // when, then: 정확히 8MB
        AtomicLong read = readAll(filter, put(new byte[(int) EIGHT_MB], true, "application/json"),
                new MockHttpServletResponse());
        assertThat(read.get()).isEqualTo(EIGHT_MB);
        assertThat(resolved).isEmpty();

        // when, then: 1바이트 초과는 체인을 부르지 않는다
        AtomicLong notRead = readAll(filter, put(new byte[(int) EIGHT_MB + 1], true, "application/json"),
                new MockHttpServletResponse());
        assertThat(notRead.get()).isZero();
        assertThat(resolved).hasSize(1);
        assertThat(((BusinessException) resolved.get(0)).getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void 길이를_알리지_않은_요청은_읽다가_상한을_넘으면_끊긴다() throws Exception {
        // given
        RequestBodyLimitFilter filter = new RequestBodyLimitFilter(1000, resolver);
        MockHttpServletRequest request = put(new byte[1001], false, "application/json");

        // when, then: 읽는 쪽(Jackson)이 이 예외를 받아 GlobalExceptionHandler가 400으로 바꾼다(통합 테스트에서 확인).
        // 여기서는 상한을 넘는 순간 예외가 나는지만 본다
        AtomicLong read = new AtomicLong();
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertThatThrownBy(() -> req.getInputStream().readAllBytes())
                    .isInstanceOf(RequestBodyTooLargeException.class);
            read.set(1);
        });
        assertThat(read.get()).isEqualTo(1);
    }

    @Test
    void form_형식으로_길이를_숨겨도_필터가_예외를_400으로_바꾼다() throws Exception {
        // given: form 형식은 필터가 본문을 읽다가 예외가 올라온다
        RequestBodyLimitFilter filter = new RequestBodyLimitFilter(1000, resolver);
        MockHttpServletRequest request = put(new byte[1001], false, "application/x-www-form-urlencoded");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // when
        filter.doFilter(request, response, (req, res) -> {
            try {
                req.getInputStream().readAllBytes();
            } catch (IOException e) {
                throw new ServletException(e);
            }
        });

        // then
        assertThat(resolved).hasSize(1);
        assertThat(((BusinessException) resolved.get(0)).getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void 다른_경로와_다른_메서드는_건드리지_않는다() throws Exception {
        // given
        RequestBodyLimitFilter filter = new RequestBodyLimitFilter(10, resolver);
        MockHttpServletRequest other = new MockHttpServletRequest("PUT", "/api/articles/42/read");
        other.setContent(new byte[100]);
        MockHttpServletRequest post = new MockHttpServletRequest("POST", PATH);
        post.setContent(new byte[100]);

        // when, then
        assertThat(readAll(filter, other, new MockHttpServletResponse()).get()).isEqualTo(100);
        assertThat(readAll(filter, post, new MockHttpServletResponse()).get()).isEqualTo(100);
    }
}
