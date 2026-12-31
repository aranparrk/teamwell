package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.DeliveryStatus;

/** 기업 검진 독려 재발송 결과(API-CORP-020). */
public record CorpExamReminderRetryResponse(DeliveryStatus deliveryStatus) {
}
