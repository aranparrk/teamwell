package com.teamwell.backend.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 발송 시도 한 줄(notification_deliveries). 시도할 때마다 한 줄씩 쌓는다.
 */
@Entity
@Table(name = "notification_deliveries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_id", nullable = false)
    private Long notificationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_status", nullable = false)
    private DeliveryStatus deliveryStatus;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    public NotificationDelivery(Long notificationId, DeliveryStatus deliveryStatus, String failureReason) {
        this.notificationId = notificationId;
        this.deliveryStatus = deliveryStatus;
        this.failureReason = failureReason;
    }
}
