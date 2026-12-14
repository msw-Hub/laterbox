package com.laterbox.global.error;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * 컨트롤러에 닿기 전에 난 오류(서블릿 컨테이너나 필터가 sendError로 /error에 넘긴 것)를 같은 형식으로 응답한다.
 * Boot의 BasicErrorController를 대신한다. 이 빈이 있으면 Boot의 기본 컨트롤러는 만들어지지 않는다.
 * 원래 HTTP 상태를 유지하고, 컨테이너가 준 오류 메시지는 응답에 쓰지 않는다.
 */
@Slf4j
@RestController
@RequestMapping("${spring.web.error.path:${error.path:/error}}")
public class ApiErrorController implements ErrorController {

    /** /error로 넘어온 요청을 ProblemDetail + errorCode로 응답한다. */
    @RequestMapping
    public ResponseEntity<ProblemDetail> handleError(HttpServletRequest request) {
        // 1. 컨테이너가 기록해 둔 원래 상태와 예외를 읽는다
        HttpStatusCode status = readStatus(request);
        Object path = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        Object exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);

        // 2. 상태로 errorCode를 정한다
        ErrorCode errorCode = ProblemDetailFactory.errorCodeOf(status);
        ProblemDetail problem = ProblemDetailFactory.create(status, errorCode);

        // 3. 심각도에 맞게 로그를 남긴다. 경로만 남기고 쿼리스트링은 남기지 않는다(SEC-08)
        logError(status, errorCode, path, exception);

        // 4. Accept와 상관없이 problem+json으로 응답한다
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    // 컨테이너가 기록한 상태 코드. 없거나 4xx·5xx가 아니면 500으로 본다
    private HttpStatusCode readStatus(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (value instanceof Integer code && code >= 400 && code <= 599) {
            return HttpStatusCode.valueOf(code);
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private void logError(HttpStatusCode status, ErrorCode errorCode, Object path, Object exception) {
        if (exception instanceof Throwable cause && DisconnectedClientHelper.isClientDisconnectedException(cause)) {
            log.debug("클라이언트가 연결을 끊었습니다 path={}", path);
        } else if (status.is5xxServerError()) {
            if (exception instanceof Throwable cause) {
                log.error("컨테이너 오류 path={} status={} errorCode={}", path, status.value(), errorCode, cause);
            } else {
                log.error("컨테이너 오류 path={} status={} errorCode={}", path, status.value(), errorCode);
            }
        } else if (status.value() == 401) {
            log.debug("인증 필요 path={} errorCode={}", path, errorCode);
        } else {
            log.warn("컨테이너 오류 path={} status={} errorCode={}", path, status.value(), errorCode);
        }
    }
}
