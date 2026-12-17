package com.laterbox.global.error;

import java.util.ArrayList;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * 모든 컨트롤러의 예외를 {@code ProblemDetail + errorCode} 응답으로 바꾼다(docs/API.md 1.3).
 *
 * <p>응답의 detail에는 {@link ErrorCode}의 고정 문구만 쓴다. 예외 메시지와 Jackson·Spring 내부 메시지는 응답에 나가지 않고,
 * 로그에도 입력값과 본문은 남기지 않는다(SEC-08). 로그는 4xx는 warn(스택 없음), 401은 debug, 5xx는 error(스택 포함)다.
 *
 * <p>Spring 내장 예외는 {@link #handleExceptionInternal} 한 곳에서 errorCode를 붙인다. 입력칸을 알 수 있는 오류만
 * VALIDATION_ERROR와 fieldErrors로 따로 만들고, 응답 헤더(405의 Allow 등)는 그대로 유지한다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String DEFAULT_FIELD_MESSAGE = "입력값이 올바르지 않습니다.";
    private static final String TYPE_MISMATCH_MESSAGE = "값의 형식이 올바르지 않습니다.";
    private static final String MISSING_PARAMETER_MESSAGE = "필수 값이 없습니다.";
    private static final int MAX_CAUSE_DEPTH = 10; // 원인 예외를 따라 내려갈 최대 깊이(순환 방지)

    /** 코드에서 던진 업무 오류를 ErrorCode의 상태와 고정 문구로 응답한다. */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Object> handleBusinessException(BusinessException ex, WebRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        ProblemDetail problem = ProblemDetailFactory.create(errorCode);
        // 입력칸을 짚을 수 있는 오류(예: 아이디 중복)는 fieldErrors를 함께 담는다
        if (ex instanceof FieldBusinessException fieldException && !fieldException.getFieldErrors().isEmpty()) {
            problem.setProperty("fieldErrors", fieldException.getFieldErrors());
        }
        // 하루 한도 초과는 화면에 한도를 보여 주도록 dailyLimit을 함께 담는다
        if (ex instanceof DailyLimitExceededException limitException) {
            problem.setProperty("dailyLimit", limitException.getDailyLimit());
        }
        return respond(ex, errorCode, problem, new HttpHeaders(), errorCode.getStatus(), request);
    }

    /**
     * 위 어느 곳에도 걸리지 않은 예상 못한 예외를 500 INTERNAL_SERVER_ERROR로 응답한다.
     * 보안 예외는 여기서 500으로 만들지 않고 다시 던진다. 그래야 보안 필터(ExceptionTranslationFilter)가
     * 401·403으로 처리한다. 연결을 끊은 클라이언트는 서버 오류가 아니므로 error 로그 없이 끝낸다.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(Exception ex, WebRequest request) throws Exception {
        // 1. 보안 예외는 삼키지 않고 보안 필터로 넘긴다
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
            throw ex;
        }

        // 2. 클라이언트가 연결을 끊은 경우는 응답할 곳이 없다
        if (DisconnectedClientHelper.isClientDisconnectedException(ex)) {
            log.debug("클라이언트가 연결을 끊었습니다 {}", request.getDescription(false));
            return null;
        }

        // 3. 그 밖의 예외는 500으로 응답한다
        ErrorCode errorCode = ErrorCode.INTERNAL_SERVER_ERROR;
        ProblemDetail problem = ProblemDetailFactory.create(errorCode);
        return respond(ex, errorCode, problem, new HttpHeaders(), errorCode.getStatus(), request);
    }

    /** 내장 예외 가운데 입력칸을 모르는 것(404, 405, 415 등)의 공통 처리. 상태로 errorCode를 정한다. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        // 1. 상태만으로 errorCode를 정한다. super가 만든 body(예외 메시지가 든 detail)는 쓰지 않는다
        ErrorCode errorCode = ProblemDetailFactory.errorCodeOf(statusCode);
        ProblemDetail problem = ProblemDetailFactory.create(statusCode, errorCode);

        // 2. 응답한다
        return respond(ex, errorCode, problem, headers, statusCode, request);
    }

    /** 본문 검증(@Valid) 실패. 입력칸별 오류를 fieldErrors로 담는다. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 1. 입력칸 오류를 모은다
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        for (FieldError fieldError : ex.getFieldErrors()) {
            fieldErrors.add(new FieldErrorDetail(fieldError.getField(), messageOfFieldError(fieldError)));
        }
        // 클래스 단위 검증(예: 비밀번호 확인 불일치)은 입력칸이 없어 객체 이름을 field로 쓴다
        for (ObjectError globalError : ex.getGlobalErrors()) {
            fieldErrors.add(new FieldErrorDetail(ex.getObjectName(), messageOf(globalError.getDefaultMessage())));
        }

        // 2. 응답한다
        return respondValidation(ex, fieldErrors, headers, status, request);
    }

    /** 파라미터 검증(@RequestParam, @PathVariable 등에 붙인 제약) 실패. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 1. 반환값 검증 실패(500)는 사용자 입력 오류가 아니다
        if (!status.is4xxClientError()) {
            return handleExceptionInternal(ex, null, headers, status, request);
        }

        // 2. 파라미터별 오류를 모은다
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors parameterErrors) {
                // @Valid 객체 파라미터: 객체 안의 입력칸 이름을 쓴다
                for (FieldError fieldError : parameterErrors.getFieldErrors()) {
                    fieldErrors.add(new FieldErrorDetail(fieldError.getField(), messageOfFieldError(fieldError)));
                }
                for (ObjectError globalError : parameterErrors.getGlobalErrors()) {
                    fieldErrors.add(new FieldErrorDetail(parameterErrors.getObjectName(), messageOf(globalError.getDefaultMessage())));
                }
            } else {
                // 단일 값 파라미터: 파라미터 이름을 쓴다
                String parameterName = result.getMethodParameter().getParameterName();
                for (MessageSourceResolvable error : result.getResolvableErrors()) {
                    fieldErrors.add(new FieldErrorDetail(nameOf(parameterName), messageOf(error.getDefaultMessage())));
                }
            }
        }

        // 3. 응답한다
        return respondValidation(ex, fieldErrors, headers, status, request);
    }

    /** 파라미터 형식 불일치(숫자가 아닌 ID 등). 파라미터 이름을 알 수 있으면 VALIDATION_ERROR다. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 1. 이름을 모르면 입력칸 오류로 만들 수 없다
        if (ex.getPropertyName() == null) {
            return handleExceptionInternal(ex, null, headers, status, request);
        }

        // 2. 입력칸 하나의 오류로 응답한다. 보낸 값은 응답에 담지 않는다
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        fieldErrors.add(new FieldErrorDetail(ex.getPropertyName(), TYPE_MISMATCH_MESSAGE));
        return respondValidation(ex, fieldErrors, headers, status, request);
    }

    /** 필수 파라미터 누락. */
    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        fieldErrors.add(new FieldErrorDetail(ex.getParameterName(), MISSING_PARAMETER_MESSAGE));
        return respondValidation(ex, fieldErrors, headers, status, request);
    }

    /**
     * 요청 본문을 읽지 못한 경우. 필드를 알 수 있는 형식 불일치(모르는 enum 등)는 VALIDATION_ERROR,
     * 깨진 JSON처럼 필드를 알 수 없는 것은 INVALID_REQUEST다. Jackson의 메시지는 본문 조각을 담을 수 있어 응답·로그에 쓰지 않는다.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 1. 크기 상한을 넘겨 읽다가 끊긴 요청은 길이 오류(VALIDATION_ERROR)다. 원인 예외 중 필드 경로를 가진 형식 불일치를 찾는다
        if (hasBodyTooLargeCause(ex)) {
            List<FieldErrorDetail> sizeErrors = new ArrayList<>();
            sizeErrors.add(new FieldErrorDetail("body", "요청이 너무 큽니다."));
            return respondValidation(ex, sizeErrors, headers, status, request);
        }
        String fieldName = findFieldName(ex);

        // 2. 필드를 알 수 없으면 일반 잘못된 요청이다
        if (fieldName.isEmpty()) {
            return handleExceptionInternal(ex, null, headers, status, request);
        }

        // 3. 필드를 알면 입력칸 오류로 응답한다
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        fieldErrors.add(new FieldErrorDetail(fieldName, TYPE_MISMATCH_MESSAGE));
        return respondValidation(ex, fieldErrors, headers, status, request);
    }

    // 입력칸 오류가 있는 400 VALIDATION_ERROR로 응답한다
    private ResponseEntity<Object> respondValidation(
            Exception ex, List<FieldErrorDetail> fieldErrors, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetailFactory.createValidation(fieldErrors);
        return respond(ex, ErrorCode.VALIDATION_ERROR, problem, headers, status, request);
    }

    /**
     * 오류 응답을 만드는 마지막 단계. 모든 오류 응답이 여기를 지난다.
     * 응답이 이미 시작됐으면 쓰지 않고(null) 서버 오류로 세지 않는다.
     */
    private ResponseEntity<Object> respond(
            Exception ex, ErrorCode errorCode, ProblemDetail problem, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        // 1. 응답이 이미 나가기 시작했으면 바꿀 수 없다. 500 error가 아니라 warn으로만 남긴다
        if (isResponseCommitted(request)) {
            log.warn("응답이 이미 시작되어 오류 응답을 쓰지 못했습니다 {} 예외={}",
                    request.getDescription(false), ex.getClass().getSimpleName(), ex);
            return null;
        }

        // 2. 심각도에 맞게 로그를 남긴다
        logProblem(ex, errorCode, status, request);

        // 3. 예외가 준 헤더(405의 Allow 등)를 유지하고, 요청의 Accept와 상관없이 problem+json으로 응답한다
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.addAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return createResponseEntity(problem, responseHeaders, status, request);
    }

    // 상태에 따라 로그 심각도를 나눈다. URL은 쿼리스트링 없는 경로만, 입력값과 본문은 남기지 않는다(SEC-08)
    private void logProblem(Exception ex, ErrorCode errorCode, HttpStatusCode status, WebRequest request) {
        String where = request.getDescription(false);
        if (status.is5xxServerError()) {
            log.error("서버 오류 {} status={} errorCode={}", where, status.value(), errorCode, ex);
        } else if (status.value() == 401) {
            log.debug("인증 필요 {} errorCode={}", where, errorCode);
        } else {
            log.warn("요청 오류 {} status={} errorCode={} 원인={}", where, status.value(), errorCode, describeCause(ex));
        }
    }

    // 로그에 남길 원인. 업무 오류는 개발자가 쓴 설명을, 그 밖은 예외 종류만 남긴다(내장 예외 메시지는 입력값을 담을 수 있다)
    private String describeCause(Exception ex) {
        if (ex instanceof BusinessException) {
            return ex.getMessage();
        }
        return ex.getClass().getSimpleName();
    }

    // 응답이 이미 클라이언트로 나가기 시작했는지 확인한다
    private boolean isResponseCommitted(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            HttpServletResponse response = servletWebRequest.getResponse();
            return response != null && response.isCommitted();
        }
        return false;
    }

    // 원인 예외 중에 요청 크기 상한 초과가 있는지 본다
    private boolean hasBodyTooLargeCause(Throwable ex) {
        Throwable cause = ex.getCause();
        int depth = 0;
        while (cause != null && depth < MAX_CAUSE_DEPTH) {
            if (cause instanceof com.laterbox.global.security.RequestBodyTooLargeException) {
                return true;
            }
            cause = cause.getCause();
            depth++;
        }
        return false;
    }

    // 원인 예외를 따라가며 필드 경로가 있는 Jackson 형식 불일치를 찾아 "items[0].type" 같은 이름으로 만든다. 없으면 빈 문자열
    private String findFieldName(Throwable ex) {
        Throwable cause = ex.getCause();
        int depth = 0;
        while (cause != null && depth < MAX_CAUSE_DEPTH) {
            if (cause instanceof MismatchedInputException mismatched) {
                return toFieldName(mismatched.getPath());
            }
            cause = cause.getCause();
            depth++;
        }
        return "";
    }

    // Jackson 경로(속성 이름과 배열 위치)를 점과 대괄호 표기로 바꾼다
    private String toFieldName(List<JacksonException.Reference> path) {
        StringBuilder fieldName = new StringBuilder();
        for (JacksonException.Reference reference : path) {
            if (reference.getPropertyName() != null) {
                if (fieldName.length() > 0) {
                    fieldName.append('.');
                }
                fieldName.append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) { // 이름도 순서도 모르면 -1이므로 적지 않는다
                fieldName.append('[').append(reference.getIndex()).append(']');
            }
        }
        return fieldName.toString();
    }

    // 바인딩(형식 변환) 실패의 기본 메시지는 입력값과 내부 정보를 담으므로 고정 문구를 쓴다. 그 밖은 검증 메시지를 쓴다
    private String messageOfFieldError(FieldError fieldError) {
        if (fieldError.isBindingFailure()) {
            return TYPE_MISMATCH_MESSAGE;
        }
        return messageOf(fieldError.getDefaultMessage());
    }

    // 문구가 비어 있으면 기본 문구를 쓴다
    private String messageOf(String message) {
        if (message == null || message.isBlank()) {
            return DEFAULT_FIELD_MESSAGE;
        }
        return message;
    }

    // 이름을 모르면 빈 문자열을 쓴다
    private String nameOf(String name) {
        if (name == null) {
            return "";
        }
        return name;
    }
}
