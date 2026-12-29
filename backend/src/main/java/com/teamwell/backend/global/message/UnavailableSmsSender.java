package com.teamwell.backend.global.message;

/**
 * 솔라피 설정값이 없을 때 local이 아닌 환경에서 쓰는 구현({@link SmsSenderConfig}).
 * 보내지 못한 것을 성공으로 넘기지 않도록 항상 예외를 던진다.
 */
public class UnavailableSmsSender implements SmsSender {

    @Override
    public void send(String phoneNumber, String content) {
        throw new MessageSendException("문자 발송 설정값이 없습니다.");
    }
}
