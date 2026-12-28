package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 한 번만 꺼내는 보관함 테스트. 시계를 가짜로 바꿔 만료를 기다리지 않는다.
 */
class OneTimeStoreTest {

    private static final Duration EXPIRATION = Duration.ofMinutes(10);
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private final Clock clock = mock(Clock.class);
    private final OneTimeStore<String> store = new OneTimeStore<>(EXPIRATION, clock);

    @Test
    @DisplayName("UT-BE-AUTH-119 맡긴 값은 그 열쇠로 한 번만 꺼낼 수 있고 만료되면 꺼낼 수 없다")
    void takesOnceBeforeExpiration() {
        when(clock.instant()).thenReturn(START);
        String first = store.put("first").key();
        String second = store.put("second").key();

        assertThat(store.take("unknown-key")).isEmpty();
        assertThat(store.take(null)).isEmpty();
        assertThat(store.take(first)).contains("first");
        assertThat(store.take(first)).isEmpty();

        when(clock.instant()).thenReturn(START.plus(EXPIRATION));
        assertThat(store.take(second)).isEmpty();
    }
}
