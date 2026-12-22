package com.teamwell.backend.global.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 개발용 메일 발송. 실제로 보내지 않고 서버 로그에 출력한다.
 * 초대링크가 로그에 그대로 남으므로 local 프로필에서만 만든다.
 */
@Component
@Profile("local")
public class LocalMailSender implements MailSender {

    private static final Logger log = LoggerFactory.getLogger(LocalMailSender.class);

    @Override
    public void send(String email, String subject, String content) {
        log.info("[개발용 메일] 받는 주소: {}, 제목: {}, 내용: {}", email, subject, content);
    }
}
