package com.teamwell.backend.examsubmission;

/**
 * PDF 저장소에서 파일을 읽거나 저장하거나 지우지 못했을 때의 예외.
 * 서비스가 읽기 실패는 500 INTERNAL_ERROR, 저장 실패는 503 SERVICE_UNAVAILABLE로 바꾼다.
 */
public class PdfStorageException extends RuntimeException {

    public PdfStorageException(String message) {
        super(message);
    }

    public PdfStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
