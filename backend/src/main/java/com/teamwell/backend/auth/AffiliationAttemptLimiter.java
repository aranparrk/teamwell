package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;

import com.teamwell.backend.global.error.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 소속 확인 실패 횟수를 IP별로 센다. 사번을 마구 넣어 보며 재직자를 찾는 것을 막는다.
 */
@Component
public class AffiliationAttemptLimiter {

    private final RequestCounter counter;

    @Autowired
    public AffiliationAttemptLimiter(
            @Value("${teamwell.auth.affiliation-max-failures}") int maxFailures,
            @Value("${teamwell.auth.affiliation-failure-window}") Duration window
    ) {
        this(maxFailures, window, Clock.systemUTC());
    }

    /** 테스트에서 시간을 바꿔 끼울 때 쓴다. */
    AffiliationAttemptLimiter(int maxFailures, Duration window, Clock clock) {
        this.counter = new RequestCounter(maxFailures, window, clock);
    }

    /**
     * 확인을 시작하기 전에 한 번으로 센다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 정한 시간 안에 허용 횟수를 넘김
     */
    public void start(String ip) {
        counter.add(ip);
    }

    /** 맞게 입력한 요청은 실패가 아니므로 센 것을 되돌린다. */
    public void succeed(String ip) {
        counter.undo(ip);
    }
}
