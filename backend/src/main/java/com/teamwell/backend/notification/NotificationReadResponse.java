package com.teamwell.backend.notification;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 알림 읽음 처리 응답(API-COMMON-002).
 */
public record NotificationReadResponse(
        @Schema(description = "알림 ID", example = "1101")
        Long notificationId,

        @Schema(description = "처음 읽은 시각(UTC). 이미 읽었으면 기존 값", example = "2026-12-18T00:10:00Z")
        Instant readAt) {
}
