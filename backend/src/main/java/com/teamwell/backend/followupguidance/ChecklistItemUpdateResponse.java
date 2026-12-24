package com.teamwell.backend.followupguidance;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 실천 항목 완료·해제 결과(API-EMP-013).
 */
public record ChecklistItemUpdateResponse(
        @Schema(description = "항목 ID", example = "101")
        Long itemId,

        @Schema(description = "완료 시각(UTC). 해제했으면 null", example = "2026-12-17T07:40:00Z", nullable = true)
        Instant completedAt) {
}
