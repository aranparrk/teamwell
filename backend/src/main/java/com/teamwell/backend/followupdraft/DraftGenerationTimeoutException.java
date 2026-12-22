package com.teamwell.backend.followupdraft;

/**
 * 정해진 시간 안에 AI 서비스가 답하지 않았다.
 */
public class DraftGenerationTimeoutException extends DraftGenerationException {

    public DraftGenerationTimeoutException(String message) {
        super(message);
    }
}
