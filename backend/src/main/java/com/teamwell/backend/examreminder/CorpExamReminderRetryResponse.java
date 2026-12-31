package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.DeliveryStatus;
import java.time.Instant;

/** 기업 검진 독려 재발송 결과(API-CORP-020). */
public record CorpExamReminderRetryResponse(Long notificationId, DeliveryStatus deliveryStatus, Instant attemptedAt,
        String failureReason) {
}
