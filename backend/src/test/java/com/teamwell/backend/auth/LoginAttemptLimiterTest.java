package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 로그인 잠금 테스트. 스프링과 DB 없이 돌고, 시계를 가짜로 바꿔 10분을 기다리지 않는다.
 */
class LoginAttemptLimiterTest {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(10);
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final String EMAIL = "lock-test@teamwell.test";
    private static final String OTHER_EMAIL = "lock-other@teamwell.test";

    private final Clock clock = mock(Clock.class);
    private LoginAttemptLimiter limiter;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(START);
        limiter = new LoginAttemptLimiter(MAX_FAILURES, LOCK_DURATION, clock);
    }

    @Test
    @DisplayName("UT-BE-AUTH-073 같은 이메일로 5번 틀리면 다음 로그인은 429이고 다른 이메일은 막지 않는다")
    void locksEmailAfterMaxFailures() {
        fail(MAX_FAILURES);

        assertLocked();
        assertThatCode(() -> limiter.start(OTHER_EMAIL)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT-BE-AUTH-074 5번째 실패부터 10분이 지나야 잠금이 풀리고, 잠긴 동안의 시도는 시간을 늘리지 않는다")
    void unlocksTenMinutesAfterLastFailure() {
        fail(MAX_FAILURES - 1);
        Instant lastFailure = START.plus(Duration.ofMinutes(9));
        when(clock.instant()).thenReturn(lastFailure);
        fail(1);

        when(clock.instant()).thenReturn(lastFailure.plus(LOCK_DURATION).minusSeconds(1));
        assertLocked();

        when(clock.instant()).thenReturn(lastFailure.plus(LOCK_DURATION));
        assertThatCode(() -> limiter.start(EMAIL)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT-BE-AUTH-075 로그인에 성공하면 틀린 횟수를 0부터 다시 센다")
    void successClearsFailures() {
        fail(MAX_FAILURES - 1);
        limiter.start(EMAIL);
        limiter.succeed(EMAIL);

        assertThatCode(() -> fail(MAX_FAILURES)).doesNotThrowAnyException();
        assertLocked();
    }

    @Test
    @DisplayName("UT-BE-AUTH-168 틀리면 문구에 횟수를 붙이고, 마지막 실패와 잠긴 뒤에는 설정한 횟수와 잠금 시간을 알려 준다")
    void failureTellsCountAndLockDuration() {
        LoginAttemptLimiter shortLimiter = new LoginAttemptLimiter(2, Duration.ofMinutes(3), clock);
        String lockedMessage = "%d번 틀려 %d분 동안 잠김";

        BusinessException first = shortLimiter.failure(
                shortLimiter.start(EMAIL, lockedMessage), "틀림", lockedMessage);
        assertThat(first.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(first).hasMessage("틀림 (1/2)");

        BusinessException last = shortLimiter.failure(
                shortLimiter.start(EMAIL, lockedMessage), "틀림", lockedMessage);
        assertThat(last.getErrorCode()).isEqualTo(ErrorCode.RATE_LIMITED);
        assertThat(last).hasMessage("2번 틀려 3분 동안 잠김");

        assertThatThrownBy(() -> shortLimiter.start(EMAIL, lockedMessage)).hasMessage("2번 틀려 3분 동안 잠김");
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            limiter.start(EMAIL);
        }
    }

    private void assertLocked() {
        assertThatThrownBy(() -> limiter.start(EMAIL))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.RATE_LIMITED));
    }
}
