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
 * 로그인 실패 횟수를 이메일별로 세고, 허용 횟수만큼 틀리면 마지막 실패부터 정한 시간 동안 막는다.
 * 없는 이메일도 똑같이 센다. 있는 이메일만 막으면 429를 보고 가입 여부를 알 수 있다.
 * <p>
 * 횟수는 서버 메모리에만 둔다. 서버를 다시 켜면 0부터 센다.
 */
@Component
public class LoginAttemptLimiter {

    private static final String LOCKED_MESSAGE = "로그인에 여러 번 실패했습니다. 잠시 후 다시 시도해 주세요.";

    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, Failure> failures = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptLimiter(
            @Value("${teamwell.auth.login-max-failures}") int maxFailures,
            @Value("${teamwell.auth.login-lock-duration}") Duration lockDuration
    ) {
        this(maxFailures, lockDuration, Clock.systemUTC());
    }

    /** 테스트에서 시간을 바꿔 끼울 때 쓴다. */
    LoginAttemptLimiter(int maxFailures, Duration lockDuration, Clock clock) {
        this.maxFailures = maxFailures;
        this.lockDuration = lockDuration;
        this.clock = clock;
    }

    /**
     * 비밀번호를 비교하기 전에 실패 한 번으로 먼저 센다. 맞으면 succeed로 지운다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 이미 허용 횟수만큼 틀려서 잠긴 이메일
     */
    public void start(String email) {
        start(email, LOCKED_MESSAGE);
    }

    /** 로그인이 아닌 화면에서 비밀번호를 확인할 때 쓴다. 횟수는 로그인과 함께 세고, 잠겼을 때 문구만 바꾼다. */
    public void start(String email, String lockedMessage) {
        Instant now = clock.instant();
        failures.values().removeIf(failure -> !now.isBefore(failure.expiresAt()));
        failures.compute(email, (key, saved) -> {
            int count = saved == null ? 0 : saved.count();
            if (count >= maxFailures) {
                throw new BusinessException(ErrorCode.RATE_LIMITED, lockedMessage);
            }
            return new Failure(count + 1, now.plus(lockDuration));
        });
    }

    /** 비밀번호가 맞았으면 그동안 틀린 횟수를 지운다. */
    public void succeed(String email) {
        failures.remove(email);
    }

    private record Failure(int count, Instant expiresAt) {
    }
}
