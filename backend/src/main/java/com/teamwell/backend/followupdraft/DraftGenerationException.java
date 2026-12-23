package com.teamwell.backend.followupdraft;

/**
 * AI 서비스가 초안을 만들지 못했다. 서비스가 503 SERVICE_UNAVAILABLE로 바꾼다.
 * 메시지에는 AI 요청·응답 내용을 넣지 않는다(COM-08).
 */
public class DraftGenerationException extends RuntimeException {

    public DraftGenerationException(String message) {
        super(message);
    }
}
