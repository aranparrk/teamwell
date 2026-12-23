package com.teamwell.backend.followup;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 대상 지정 결과(API-HEALTH-007).
 */
public record FollowUpCaseCreateResponse(
        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "사후관리 상태. 지정 직후는 안내 전(PENDING)", example = "PENDING")
        FollowUpStatus status,

        @Schema(description = "지정 시각(UTC)", example = "2026-12-17T05:20:00Z")
        Instant designatedAt) {
}
