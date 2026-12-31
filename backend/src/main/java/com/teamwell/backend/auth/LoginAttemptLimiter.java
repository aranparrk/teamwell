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

    /** 숫자 자리에는 허용 횟수와 잠금 시간(분)이 차례로 들어간다. */
    static final String LOCKED_MESSAGE = "로그인에 %d번 실패해 %d분 동안 로그인할 수 없습니다. "
            + "비밀번호를 잊었다면 비밀번호 재설정을 이용해 주세요.";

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
     * 비밀번호를 비교하기 전에 실패 한 번으로 먼저 센다. 맞으면 succeed로 지우고, 틀리면 failure가 만든 예외를 던진다.
     *
     * @return 이번이 몇 번째 시도인지. failure에 그대로 넘긴다
     * @throws BusinessException 429 RATE_LIMITED: 이미 허용 횟수만큼 틀려서 잠긴 이메일
     */
    public int start(String email) {
        return start(email, LOCKED_MESSAGE);
    }

    /** 로그인이 아닌 화면에서 비밀번호를 확인할 때 쓴다. 횟수는 로그인과 함께 세고, 잠겼을 때 문구만 바꾼다. */
    public int start(String email, String lockedMessage) {
        Instant now = clock.instant();
        failures.values().removeIf(failure -> !now.isBefore(failure.expiresAt()));
        return failures.compute(email, (key, saved) -> {
            int count = saved == null ? 0 : saved.count();
            if (count >= maxFailures) {
                throw locked(lockedMessage);
            }
            return new Failure(count + 1, now.plus(lockDuration));
        }).count();
    }

    /**
     * 비밀번호가 틀렸을 때 던질 예외를 만든다. 아직 잠기지 않았으면 문구 뒤에 틀린 횟수를 붙인다. 예: (1/5)
     *
     * @param attempt start가 준 값
     * @return 401 INVALID_CREDENTIALS, 허용 횟수를 채운 마지막 실패면 429 RATE_LIMITED
     */
    public BusinessException failure(int attempt, String wrongMessage, String lockedMessage) {
        if (attempt >= maxFailures) {
            return locked(lockedMessage);
        }
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS,
                "%s (%d/%d)".formatted(wrongMessage, attempt, maxFailures));
    }

    /** 비밀번호가 맞았으면 그동안 틀린 횟수를 지운다. */
    public void succeed(String email) {
        failures.remove(email);
    }

    private BusinessException locked(String lockedMessage) {
        return new BusinessException(ErrorCode.RATE_LIMITED,
                lockedMessage.formatted(maxFailures, lockDuration.toMinutes()));
    }

    private record Failure(int count, Instant expiresAt) {
    }
}
