package com.teamwell.backend.global.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * 실패 응답 본문: {"error": {"code", "message", "fieldErrors"}}.
 * fieldErrors는 입력값 검증 실패처럼 필요할 때만 내려간다.
 */
public record ErrorResponse(Error error) {

    public static ErrorResponse of(ErrorCode code, String message) {
        return new ErrorResponse(new Error(code.name(), message, null));
    }

    public static ErrorResponse of(ErrorCode code, String message, List<FieldError> fieldErrors) {
        return new ErrorResponse(new Error(code.name(), message, fieldErrors));
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Error(String code, String message, List<FieldError> fieldErrors) {
    }

    public record FieldError(String field, String message) {
    }
}
