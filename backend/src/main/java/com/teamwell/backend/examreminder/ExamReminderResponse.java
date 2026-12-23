package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** 추가검진 재안내 결과(API-HEALTH-019). */
public record ExamReminderResponse(
        @Schema(description = "만든 알림 ID", example = "1201")
        Long notificationId,

        @Schema(description = "발송 결과. 실패하면 API-HEALTH-016으로 다시 보낸다", example = "SENT")
        DeliveryStatus deliveryStatus
) {
}
