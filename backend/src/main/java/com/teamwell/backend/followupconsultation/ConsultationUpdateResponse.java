package com.teamwell.backend.followupconsultation;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상담 완료·취소 결과(API-HEALTH-021).
 */
public record ConsultationUpdateResponse(
        @Schema(description = "상담 ID", example = "1301")
        Long consultationId,

        @Schema(description = "처리 후 상태. COMPLETED, CANCELED", example = "COMPLETED")
        String status,

        @Schema(description = "완료 메모. 취소면 null", example = "확진검사 예약을 안내함", nullable = true)
        String memo,

        @Schema(description = "완료 시각(UTC). 취소면 null", example = "2027-01-05T05:40:00Z", nullable = true)
        Instant completedAt,

        @Schema(description = "취소 시각(UTC). 완료면 null", example = "2027-01-04T05:00:00Z", nullable = true)
        Instant canceledAt) {
}
