package com.teamwell.backend.followupguidance;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 발송 실패 알림 다시 보내기 결과(API-HEALTH-016). 다시 보내기가 또 실패해도 기록은 남으므로 201이고 deliveryStatus로 구분한다.
 */
public record NotificationDeliveryRetryResponse(
        @Schema(description = "발송 결과. SENT(성공), FAILED(실패)", example = "SENT")
        DeliveryStatus deliveryStatus,

        @Schema(description = "처리 후 사후관리 상태. 사후관리 안내가 아니면 null", example = "IN_PROGRESS", nullable = true)
        FollowUpStatus caseStatus,

        @Schema(description = "이번에 만든 추가검진. 만들지 않았으면 null", nullable = true)
        FollowUpGuidanceSendResponse.AdditionalExam additionalExam) {
}
