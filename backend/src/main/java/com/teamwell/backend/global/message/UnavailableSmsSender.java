package com.teamwell.backend.global.message;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 문자 발송 업체가 정해지기 전까지 local이 아닌 환경에서 쓰는 구현.
 * 보내지 못한 것을 성공으로 넘기지 않도록 항상 예외를 던진다.
 * 업체가 정해지면 이 클래스를 실제 발송 구현으로 바꾼다.
 */
@Component
@Profile("!local")
public class UnavailableSmsSender implements SmsSender {

    @Override
    public void send(String phoneNumber, String content) {
        throw new MessageSendException("문자 발송 업체가 아직 연결되지 않았습니다.");
    }
}
