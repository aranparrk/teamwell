package com.teamwell.backend.followupdraft;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 안내 초안 저장 결과(API-HEALTH-014).
 */
public record FollowUpDraftUpdateResponse(
        @Schema(description = "초안 ID", example = "1001")
        Long draftId,

        @Schema(description = "저장된 수정본. 없으면 null", example = "수정한 안내문", nullable = true)
        String editedBody,

        @Schema(description = "검토 완료 시각(UTC). 검토 완료가 아니면 null", example = "2026-12-17T05:28:00Z",
                nullable = true)
        Instant reviewedAt) {
}
