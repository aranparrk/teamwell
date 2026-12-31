package com.teamwell.backend.followupguidance;

import java.time.Instant;

import com.teamwell.backend.followup.FollowUpStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내가 받은 사후관리 안내 한 줄(API-EMP-011).
 */
public record MyFollowUpGuidanceListItemResponse(
        @Schema(description = "안내(알림) ID", example = "55")
        Long notificationId,

        @Schema(description = "사후관리 건 ID", example = "7")
        Long caseId,

        @Schema(description = "제목", example = "사후관리 안내")
        String title,

        @Schema(description = "사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus caseStatus,

        @Schema(description = "처음 발송에 성공한 시각(UTC)", example = "2026-12-10T00:00:00Z")
        Instant sentAt,

        @Schema(description = "처음 읽은 시각(UTC). 아직 안 읽었으면 null", example = "2026-12-10T01:00:00Z",
                nullable = true)
        Instant readAt,

        @Schema(description = "실천 항목 수", example = "3")
        int checklistTotal,

        @Schema(description = "완료한 실천 항목 수", example = "2")
        int checklistCompleted) {
}
