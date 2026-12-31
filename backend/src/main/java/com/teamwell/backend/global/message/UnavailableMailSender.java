package com.teamwell.backend.global.message;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 실제 발송 프로필이 없는 환경에서 쓰는 구현.
 * 보내지 못한 것을 성공으로 넘기지 않도록 항상 예외를 던진다.
 */
@Component
@Profile("!local & !gmail")
public class UnavailableMailSender implements MailSender {

    @Override
    public void send(String email, String subject, String content) {
        throw new MessageSendException("메일 발송 업체가 아직 연결되지 않았습니다.");
    }
}
