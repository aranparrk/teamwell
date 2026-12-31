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
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 비밀번호 재설정 횟수 제한 테스트. 스프링과 DB 없이 돌고, 시계를 가짜로 바꿔 30초를 기다리지 않는다.
 */
class PasswordResetLimiterTest {

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final Duration RESEND_INTERVAL = Duration.ofSeconds(30);
    private static final byte[] TOKEN_HASH = {1, 2, 3};
    private static final String IP = "192.0.2.1";

    private final Clock clock = mock(Clock.class);
    private PasswordResetLimiter limiter;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(START);
        limiter = new PasswordResetLimiter(5, 20, WINDOW, RESEND_INTERVAL, 5, WINDOW, 5, clock);
        limiter.recordFirstSend(TOKEN_HASH);
    }

    @Test
    @DisplayName("UT-BE-AUTH-085 인증번호를 보낸 지 30초가 지나야 다시 보낼 수 있다")
    void resendWaitsForInterval() {
        when(clock.instant()).thenReturn(START.plus(RESEND_INTERVAL).minusSeconds(1));
        assertRateLimited(() -> limiter.startResend(TOKEN_HASH, IP));

        when(clock.instant()).thenReturn(START.plus(RESEND_INTERVAL));
        assertThatCode(() -> limiter.startResend(TOKEN_HASH, IP)).doesNotThrowAnyException();
        assertRateLimited(() -> limiter.startResend(TOKEN_HASH, IP));
    }

    @Test
    @DisplayName("UT-BE-AUTH-086 한 증표로는 처음 발송까지 합쳐 5번만 보낼 수 있다")
    void resendCountIsLimited() {
        for (int i = 1; i < 5; i++) {
            when(clock.instant()).thenReturn(START.plus(RESEND_INTERVAL.multipliedBy(i)));
            limiter.startResend(TOKEN_HASH, IP);
        }

        when(clock.instant()).thenReturn(START.plus(RESEND_INTERVAL.multipliedBy(5)));
        assertRateLimited(() -> limiter.startResend(TOKEN_HASH, IP));
    }

    private void assertRateLimited(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.RATE_LIMITED));
    }
}
