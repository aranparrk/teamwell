package com.teamwell.backend.global.message;

/**
 * 문자나 메일을 보내지 못했을 때 던지는 예외.
 * 사용자에게 어떻게 응답할지는 발송을 부른 쪽에서 정한다.
 */
public class MessageSendException extends RuntimeException {

    public MessageSendException(String message) {
        super(message);
    }

    public MessageSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
