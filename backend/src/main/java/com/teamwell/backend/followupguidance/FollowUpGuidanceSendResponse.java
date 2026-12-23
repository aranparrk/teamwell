package com.teamwell.backend.followupguidance;

import java.time.LocalDate;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 안내 발송 결과(API-HEALTH-015). 발송에 실패해도 알림은 만들어지므로 201이고 deliveryStatus로 구분한다.
 */
public record FollowUpGuidanceSendResponse(
        @Schema(description = "새 알림 ID", example = "1101")
        Long notificationId,

        @Schema(description = "발송 결과. SENT(성공), FAILED(실패)", example = "SENT")
        DeliveryStatus deliveryStatus,

        @Schema(description = "처리 후 사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus caseStatus,

        @Schema(description = "이번에 만든 추가검진. 만들지 않았으면 null", nullable = true)
        AdditionalExam additionalExam) {

    /** 이번 발송으로 만든 추가검진. */
    public record AdditionalExam(
            @Schema(description = "추가검진 ID", example = "302")
            Long assignmentId,

            @Schema(description = "추가검진 차수", example = "1")
            int roundNo,

            @Schema(description = "제출 기한(한국 날짜, YYYY-MM-DD)", example = "2027-01-18")
            LocalDate dueOn) {
    }
}
