package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;

import com.teamwell.backend.global.error.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 인증번호 문자를 보낸 횟수를 전화번호별로 센다. 문자 폭탄과 발송 비용을 막는다.
 */
@Component
public class SmsSendLimiter {

    private final RequestCounter counter;

    public SmsSendLimiter(
            @Value("${teamwell.auth.sms-max-sends}") int maxSends,
            @Value("${teamwell.auth.sms-send-window}") Duration window
    ) {
        this.counter = new RequestCounter(maxSends, window, Clock.systemUTC());
    }

    /**
     * 문자를 보내기 전에 한 번으로 센다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 정한 시간 안에 허용 횟수를 넘김
     */
    public void start(String phoneNumber) {
        counter.add(phoneNumber);
    }

    /** 보내지 못한 문자는 세지 않는다. */
    public void fail(String phoneNumber) {
        counter.undo(phoneNumber);
    }
}
