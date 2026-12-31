package com.teamwell.backend.global.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 개발용 문자 발송. 실제로 보내지 않고 서버 로그에 출력한다.
 * 인증번호가 로그에 그대로 남으므로 local 프로필에서만 만든다({@link SmsSenderConfig}).
 */
public class LocalSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LocalSmsSender.class);

    @Override
    public void send(String phoneNumber, String content) {
        log.info("[개발용 문자] 받는 번호: {}, 내용: {}", phoneNumber, content);
    }
}
