package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

/**
 * 대상(IP, 전화번호)마다 정한 시간 안의 횟수를 세고, 허용 횟수를 넘으면 막는다.
 * <p>
 * 횟수는 서버 메모리에만 둔다. 서버를 다시 켜면 0부터 세고, 서버가 여러 대면 서버마다 따로 센다(지금 배포는 1대).
 */
class RequestCounter {

    private final int maxCount;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Count> counts = new ConcurrentHashMap<>();

    RequestCounter(int maxCount, Duration window, Clock clock) {
        this.maxCount = maxCount;
        this.window = window;
        this.clock = clock;
    }

    /**
     * 일을 시작하기 전에 한 번으로 센다. 끝난 뒤에 세면 동시에 보낸 요청이 모두 제한을 통과한다.
     *
     * @return 이번 것까지 센 횟수
     * @throws BusinessException 429 RATE_LIMITED: 정한 시간 안에 허용 횟수를 넘김
     */
    int add(String key) {
        Instant now = clock.instant();
        // 시간이 지난 기록을 지워 메모리에 계속 쌓이지 않게 한다.
        counts.values().removeIf(count -> count.isExpired(now));
        Count current = counts.merge(key, new Count(1, now.plus(window)),
                (saved, first) -> new Count(Math.min(saved.value() + 1, maxCount + 1), saved.expiresAt()));
        if (current.value() > maxCount) {
            throw new BusinessException(ErrorCode.RATE_LIMITED);
        }
        return current.value();
    }

    /** 세지 않아야 할 요청이었으면 센 것을 되돌린다. */
    void undo(String key) {
        counts.computeIfPresent(key, (ignored, saved) ->
                saved.value() <= 1 ? null : new Count(saved.value() - 1, saved.expiresAt()));
    }

    private record Count(int value, Instant expiresAt) {

        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
