package com.laterbox.global.error;

import java.net.URI;
import java.util.List;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * 오류 응답 본문({@code ProblemDetail} + {@code errorCode})을 만드는 곳. 예외 처리기와 /error 컨트롤러가 같이 쓴다.
 * detail은 ErrorCode의 고정 문구만 쓰고, instance는 넣지 않는다(docs/API.md 1.3).
 */
public final class ProblemDetailFactory {

    private ProblemDetailFactory() {
    }

    /** ErrorCode의 기본 상태로 오류 본문을 만든다. */
    public static ProblemDetail create(ErrorCode errorCode) {
        return create(errorCode.getStatus(), errorCode);
    }

    /** 상태를 따로 정해 오류 본문을 만든다. INVALID_REQUEST가 415·406 같은 원래 상태를 유지할 때 쓴다. */
    public static ProblemDetail create(HttpStatusCode status, ErrorCode errorCode) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setType(URI.create("about:blank")); // 계약 예시(docs/API.md 1.3)대로 type을 응답에 명시한다
        problem.setDetail(errorCode.getMessage());
        problem.setProperty("errorCode", errorCode.name());
        return problem;
    }

    /** 입력칸별 오류가 있는 400 VALIDATION_ERROR 본문을 만든다. 목록이 비어 있으면 fieldErrors를 넣지 않는다. */
    public static ProblemDetail createValidation(List<FieldErrorDetail> fieldErrors) {
        ProblemDetail problem = create(ErrorCode.VALIDATION_ERROR);
        if (!fieldErrors.isEmpty()) {
            problem.setProperty("fieldErrors", fieldErrors);
        }
        return problem;
    }

    /**
     * HTTP 상태만 아는 오류(프레임워크 예외, 컨테이너가 보낸 오류)의 errorCode를 정한다.
     * 401 → UNAUTHORIZED, 404 → NOT_FOUND, 405 → METHOD_NOT_ALLOWED, 5xx → INTERNAL_SERVER_ERROR, 그 밖의 4xx → INVALID_REQUEST.
     * 403은 CSRF·역할·계정 상태 중 무엇인지 상태만으로 알 수 없어 INVALID_REQUEST로 둔다(docs/API.md 1.5).
     * 보안 필터가 정확한 403 코드를 직접 쓰는 것은 보안 설정 Task의 몫이다.
     */
    public static ErrorCode errorCodeOf(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return ErrorCode.INTERNAL_SERVER_ERROR;
        }
        if (status.value() == 401) {
            return ErrorCode.UNAUTHORIZED;
        }
        if (status.value() == 404) {
            return ErrorCode.NOT_FOUND;
        }
        if (status.value() == 405) {
            return ErrorCode.METHOD_NOT_ALLOWED;
        }
        return ErrorCode.INVALID_REQUEST;
    }
}
