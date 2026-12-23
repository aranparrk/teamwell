package com.teamwell.backend.followupconsultation;

import java.time.Instant;

import com.teamwell.backend.notification.DeliveryStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상담 일정 등록 결과(API-HEALTH-020).
 */
public record ConsultationCreateResponse(
        @Schema(description = "상담 ID", example = "1301")
        Long consultationId,

        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "상담 일시(UTC)", example = "2027-01-05T05:00:00Z")
        Instant scheduledAt,

        @Schema(description = "상담 장소", example = "본관 건강관리실")
        String location,

        @Schema(description = "상담 알림 ID", example = "1401")
        Long notificationId,

        @Schema(description = "알림 발송 결과. SENT, FAILED", example = "SENT")
        DeliveryStatus deliveryStatus) {
}
