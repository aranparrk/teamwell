package com.teamwell.backend.followup;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 관리 완료·지정 취소 결과(API-HEALTH-010).
 */
public record FollowUpCaseCloseResponse(
        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "처리 후 상태. COMPLETED, CANCELED", example = "COMPLETED")
        FollowUpStatus status,

        @Schema(description = "종료 사유. 완료면 CONFIRMED, 취소면 null", example = "CONFIRMED", nullable = true)
        ClosureReason closureReason,

        @Schema(description = "관리 완료 시각(UTC). 취소면 null", example = "2027-01-20T01:00:00Z", nullable = true)
        Instant completedAt,

        @Schema(description = "지정 취소 시각(UTC). 완료면 null", example = "2027-01-20T01:00:00Z", nullable = true)
        Instant canceledAt) {
}
