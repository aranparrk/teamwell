package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;

/**
 * 잠깐 맡겨 두고 한 번만 꺼내 쓰는 값의 보관함. 맡기면 추측할 수 없는 열쇠를 주고, 그 열쇠로만 꺼낼 수 있다.
 * <p>
 * 서버 메모리에만 둔다. 서버를 다시 켜면 사라지고, 서버가 여러 대면 맡긴 서버에서만 꺼낼 수 있다(지금 배포는 1대).
 */
class OneTimeStore<T> {

    private static final int KEY_BYTE_LENGTH = 32;

    private final StringKeyGenerator keyGenerator =
            new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), KEY_BYTE_LENGTH);
    private final Duration expiration;
    private final Clock clock;
    private final Map<String, Entry<T>> entries = new ConcurrentHashMap<>();

    OneTimeStore(Duration expiration, Clock clock) {
        this.expiration = expiration;
        this.clock = clock;
    }

    Stored put(T value) {
        Instant now = clock.instant();
        // 꺼내 가지 않은 옛 값을 지워 메모리에 계속 쌓이지 않게 한다.
        entries.values().removeIf(entry -> !now.isBefore(entry.expiresAt()));
        String key = keyGenerator.generateKey();
        Instant expiresAt = now.plus(expiration);
        entries.put(key, new Entry<>(value, expiresAt));
        return new Stored(key, expiresAt);
    }

    /** 값을 꺼내면서 지운다. 없는 열쇠, 이미 쓴 열쇠, 만료된 값이면 비어 있다. */
    Optional<T> take(String key) {
        if (key == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return Optional.ofNullable(entries.remove(key))
                .filter(entry -> now.isBefore(entry.expiresAt()))
                .map(Entry::value);
    }

    /** 맡긴 값을 꺼낼 열쇠와 만료 시각 */
    record Stored(String key, Instant expiresAt) {
    }

    private record Entry<T>(T value, Instant expiresAt) {
    }
}
