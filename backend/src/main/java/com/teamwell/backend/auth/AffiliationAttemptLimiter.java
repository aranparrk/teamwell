package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 소속 확인 실패 횟수를 IP별로 센다. 사번을 마구 넣어 보며 재직자를 찾는 것을 막는다.
 * <p>
 * 횟수는 서버 메모리에만 둔다. 서버를 다시 켜면 0부터 세고, 서버가 여러 대면 서버마다 따로 센다(지금 배포는 1대).
 */
@Component
public class AffiliationAttemptLimiter {

    private final int maxFailures;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Attempts> attemptsByIp = new ConcurrentHashMap<>();

    @Autowired
    public AffiliationAttemptLimiter(
            @Value("${teamwell.auth.affiliation-max-failures}") int maxFailures,
            @Value("${teamwell.auth.affiliation-failure-window}") Duration window
    ) {
        this(maxFailures, window, Clock.systemUTC());
    }

    /** 테스트에서 시간을 바꿔 끼울 때 쓴다. */
    AffiliationAttemptLimiter(int maxFailures, Duration window, Clock clock) {
        this.maxFailures = maxFailures;
        this.window = window;
        this.clock = clock;
    }

    /**
     * 확인을 시작하기 전에 한 번으로 센다. 끝난 뒤에 세면 동시에 보낸 요청이 모두 제한을 통과한다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 정한 시간 안에 허용 횟수를 넘김
     */
    public void start(String ip) {
        Instant now = clock.instant();
        // 시간이 지난 기록을 지워 메모리에 계속 쌓이지 않게 한다.
        attemptsByIp.values().removeIf(attempts -> attempts.isExpired(now));
        Attempts current = attemptsByIp.merge(ip, new Attempts(1, now.plus(window)),
                (saved, first) -> new Attempts(Math.min(saved.count() + 1, maxFailures + 1), saved.expiresAt()));
        if (current.count() > maxFailures) {
            throw new BusinessException(ErrorCode.RATE_LIMITED);
        }
    }

    /** 맞게 입력한 요청은 실패가 아니므로 센 것을 되돌린다. */
    public void succeed(String ip) {
        attemptsByIp.computeIfPresent(ip, (key, saved) ->
                saved.count() <= 1 ? null : new Attempts(saved.count() - 1, saved.expiresAt()));
    }

    private record Attempts(int count, Instant expiresAt) {

        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
