package com.teamwell.backend.followupdraft;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 안내 초안 목록의 한 줄(API-HEALTH-012).
 */
public record FollowUpDraftListItemResponse(
        @Schema(description = "초안 ID", example = "1001")
        Long draftId,

        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "초안 생성 시각(UTC)", example = "2026-12-17T05:25:00Z")
        Instant createdAt,

        @Schema(description = "검토 완료 시각(UTC). 검토 전이면 null", example = "2026-12-17T05:28:00Z", nullable = true)
        Instant reviewedAt,

        @Schema(description = "이 초안으로 보낸 안내가 한 번이라도 성공했는지", example = "false")
        boolean sent,

        @Schema(description = "AI(AI 초안) 또는 MANUAL(직접 작성)", example = "AI")
        DraftSource source) {
}
