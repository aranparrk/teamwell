package com.teamwell.backend.followup;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * DB의 DATETIME은 서버 시각(UTC)으로 저장되므로 UTC로 보고 응답용 시각으로 바꾼다.
 */
public final class UtcTimes {

    private UtcTimes() {
    }

    /** 값이 없으면 null을 돌려준다. */
    public static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
