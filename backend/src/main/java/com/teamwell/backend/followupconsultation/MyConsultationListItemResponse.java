package com.teamwell.backend.followupconsultation;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 상담 일정 한 줄(API-EMP-014). 보건 담당자가 쓴 완료 메모는 임직원에게 주지 않는다.
 */
public record MyConsultationListItemResponse(
        @Schema(description = "상담 ID", example = "3")
        Long consultationId,

        @Schema(description = "사후관리 건 ID", example = "7")
        Long caseId,

        @Schema(description = "상담 시각(UTC)", example = "2026-12-22T05:00:00Z")
        Instant scheduledAt,

        @Schema(description = "장소", example = "본사 3층 보건실")
        String location,

        @Schema(description = "상담 상태. SCHEDULED(예정), COMPLETED(완료), CANCELED(취소)", example = "SCHEDULED")
        ConsultationStatus status) {
}
