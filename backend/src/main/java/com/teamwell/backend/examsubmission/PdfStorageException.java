package com.teamwell.backend.examsubmission;

/**
 * PDF 저장소에서 파일을 읽지 못했을 때의 예외. 서비스가 500 INTERNAL_ERROR로 바꾼다.
 */
public class PdfStorageException extends RuntimeException {

    public PdfStorageException(String message) {
        super(message);
    }

    public PdfStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
