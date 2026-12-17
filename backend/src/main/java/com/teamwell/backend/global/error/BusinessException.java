package com.teamwell.backend.global.error;

/**
 * 업무 규칙 위반을 알리는 예외. 서비스에서 던지면 GlobalExceptionHandler가 공통 오류 응답으로 바꾼다.
 * 예: throw new BusinessException(ErrorCode.INVALID_STATE, "안내 발송 후에는 지정을 취소할 수 없습니다.");
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
