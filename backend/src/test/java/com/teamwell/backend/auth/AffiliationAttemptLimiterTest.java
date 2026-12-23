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
 * 소속 확인 실패 횟수 제한 테스트. 스프링과 DB 없이 돌고, 시계를 가짜로 바꿔 10분을 기다리지 않는다.
 */
class AffiliationAttemptLimiterTest {

    private static final int MAX_FAILURES = 20;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    // 문서 예시용으로 정해진 가짜 IP(RFC 5737)
    private static final String IP = "192.0.2.1";
    private static final String OTHER_IP = "192.0.2.2";

    private final Clock clock = mock(Clock.class);
    private AffiliationAttemptLimiter limiter;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(START);
        limiter = new AffiliationAttemptLimiter(MAX_FAILURES, WINDOW, clock);
    }

    @Test
    @DisplayName("UT-BE-AUTH-040 같은 IP에서 20번 틀리면 다음 요청은 429이고 다른 IP는 막지 않는다")
    void blocksIpAfterMaxFailures() {
        fail(MAX_FAILURES);

        assertBlocked();
        assertThatCode(() -> limiter.start(OTHER_IP)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("UT-BE-AUTH-041 맞게 입력한 요청은 실패 횟수로 세지 않는다")
    void successIsNotCounted() {
        fail(MAX_FAILURES - 1);
        for (int i = 0; i < MAX_FAILURES; i++) {
            limiter.start(IP);
            limiter.succeed(IP);
        }

        assertThatCode(() -> limiter.start(IP)).doesNotThrowAnyException();
        assertBlocked();
    }

    @Test
    @DisplayName("UT-BE-AUTH-042 첫 실패부터 10분이 지나면 다시 확인할 수 있다")
    void allowsAgainAfterWindow() {
        fail(MAX_FAILURES);
        when(clock.instant()).thenReturn(START.plus(WINDOW).minusSeconds(1));
        assertBlocked();

        when(clock.instant()).thenReturn(START.plus(WINDOW));

        assertThatCode(() -> limiter.start(IP)).doesNotThrowAnyException();
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            limiter.start(IP);
        }
    }

    private void assertBlocked() {
        assertThatThrownBy(() -> limiter.start(IP))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode())
                                .isEqualTo(ErrorCode.RATE_LIMITED));
    }
}
