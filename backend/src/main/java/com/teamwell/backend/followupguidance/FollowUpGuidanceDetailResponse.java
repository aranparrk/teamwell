package com.teamwell.backend.followupguidance;

import java.time.Instant;
import java.util.List;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 안내 발송 상세(API-HEALTH-018). 실제로 보낸 제목·본문과 발송 시도별 결과를 준다.
 */
public record FollowUpGuidanceDetailResponse(
        @Schema(description = "알림 ID", example = "1101")
        Long notificationId,

        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus caseStatus,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "실제 보낸 제목", example = "건강검진 사후관리 안내")
        String title,

        @Schema(description = "실제 보낸 본문", example = "예시 본문")
        String body,

        @Schema(description = "보낸 사람 이름", example = "보건담당", nullable = true)
        String createdByName,

        @Schema(description = "발송 시도 내역(오래된 순)")
        List<Delivery> deliveries,

        @Schema(description = "직원이 처음 연 시각(UTC). 아직 안 열었으면 null", nullable = true)
        Instant readAt,

        @Schema(description = "보건 담당자 본인의 건인지", example = "false")
        boolean ownRecord,

        @Schema(description = "true면 본인 건인데 다른 보건 담당자가 있어 처리할 수 없다", example = "false")
        boolean selfHandlingBlocked,

        @Schema(description = "받는 직원이 직접 보낸 안내인지", example = "false")
        boolean selfHandled,

        @Schema(description = "보낼 때 쓴 초안 ID", example = "1001", nullable = true)
        Long draftId) {

    /** 발송 시도 한 번. */
    public record Delivery(
            @Schema(description = "SENT(성공), FAILED(실패)", example = "SENT")
            DeliveryStatus deliveryStatus,

            @Schema(description = "실패 이유. 성공이면 null", nullable = true)
            String failureReason,

            @Schema(description = "시도 시각(UTC)")
            Instant attemptedAt) {
    }
}
