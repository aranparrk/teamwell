package com.teamwell.backend.notification;

/**
 * 알림 한 건을 직원에게 내보낸 결과. 실패하면 이유를 함께 담는다(notification_deliveries.failure_reason, 최대 500자).
 * 실패 이유에는 건강정보나 개인정보를 넣지 않는다(COM-08).
 */
public record DispatchResult(DeliveryStatus status, String failureReason) {

    public static DispatchResult sent() {
        return new DispatchResult(DeliveryStatus.SENT, null);
    }

    public static DispatchResult failed(String failureReason) {
        return new DispatchResult(DeliveryStatus.FAILED, failureReason);
    }
}
