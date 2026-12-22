package com.teamwell.backend.global.error;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 모든 컨트롤러의 실패 응답을 "API 공통 설계 가이드 v0.1" 5장 형식({"error": {...}})으로 맞춘다.
 * 스프링 기본 예외(잘못된 JSON, 없는 경로 등)는 상위 클래스가 받아 상태 코드에 맞는 오류 코드로 바꾼다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 스프링 기본 예외의 상태 코드 → 공통 오류 코드. 표에 없는 상태는 스프링 기본 응답을 그대로 둔다. */
    private static final Map<HttpStatus, ErrorCode> CODE_BY_STATUS = Map.of(
            HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
            HttpStatus.NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND,
            HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE,
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
            HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR
    );

    /** 업무 규칙 위반: 서비스가 정한 오류 코드와 문구를 그대로 내려준다. */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusinessException(BusinessException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, ex.getMessage()));
    }

    /**
     * 클래스에 @Validated를 붙인 컨트롤러의 @RequestParam·@PathVariable 검증 실패.
     * 이 예외는 스프링 MVC 예외가 아니라서 상위 클래스가 받지 못하므로 따로 400으로 바꾼다.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(violation -> {
                    String path = violation.getPropertyPath().toString();
                    // "list.size"처럼 메서드 이름이 앞에 붙으므로 마지막 이름만 field로 쓴다.
                    return new ErrorResponse.FieldError(
                            path.substring(path.lastIndexOf('.') + 1), violation.getMessage());
                })
                .toList();
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        return ResponseEntity.status(code.getStatus())
                .body(ErrorResponse.of(code, code.getDefaultMessage(), fieldErrors));
    }

    /** 예상하지 못한 오류: 내부 정보(SQL, 경로, 스택)는 응답에 넣지 않고 로그에만 남긴다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(Exception ex) {
        log.error("처리하지 못한 예외", ex);
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(code.getStatus()).body(ErrorResponse.of(code, code.getDefaultMessage()));
    }

    /** @Valid @RequestBody 검증 실패: 어떤 칸이 왜 틀렸는지 fieldErrors로 알려 준다. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorResponse.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        return validationFailed(fieldErrors);
    }

    /** @RequestParam·@PathVariable 검증 실패(@Validated 사용 시): 파라미터 이름을 field로 쓴다. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request
    ) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ErrorResponse.FieldError(
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        return validationFailed(fieldErrors);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request
    ) {
        ErrorCode code = CODE_BY_STATUS.get(HttpStatus.resolve(statusCode.value()));
        if (code == null) {
            return super.handleExceptionInternal(ex, body, headers, statusCode, request);
        }
        return ResponseEntity.status(statusCode).headers(headers)
                .body(ErrorResponse.of(code, code.getDefaultMessage()));
    }

    private ResponseEntity<Object> validationFailed(List<ErrorResponse.FieldError> fieldErrors) {
        ErrorCode code = ErrorCode.VALIDATION_FAILED;
        return ResponseEntity.status(code.getStatus())
                .body(ErrorResponse.of(code, code.getDefaultMessage(), fieldErrors));
    }
}
