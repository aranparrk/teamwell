package com.teamwell.backend.examsubmission;

import java.time.Instant;

import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 결과지 승인·반려·승인 취소 결과(API-HEALTH-004).
 */
public record ExamSubmissionReviewResponse(
        @Schema(description = "새 검수 이력 ID", example = "701")
        Long reviewId,

        @Schema(description = "결과지 ID", example = "501")
        Long submissionId,

        @Schema(description = "요청한 처리", example = "REJECTED")
        ReviewAction action,

        @Schema(description = "처리 후 결과지 상태", example = "REJECTED")
        ReviewStatus reviewStatus,

        @Schema(description = "처리 시각(UTC)", example = "2026-12-17T05:10:00Z")
        Instant reviewedAt,

        @Schema(description = "반려 알림 ID. 반려 때만", example = "801", nullable = true)
        Long notificationId,

        @Schema(description = "반려 알림 발송 결과. 반려 때만", example = "SENT", nullable = true)
        DeliveryStatus deliveryStatus) {
}
