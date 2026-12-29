package com.teamwell.backend.examsubmission;

/**
 * AI 서비스에 연결하지 못했거나 AI 서비스가 아직 받을 준비가 안 됐다. 잠시 뒤 다시 시도할 수 있다.
 * 메시지에는 결과지 내용이나 토큰을 넣지 않는다(COM-08).
 */
public class ExtractionUnavailableException extends RuntimeException {

    public ExtractionUnavailableException(String message) {
        super(message);
    }
}
