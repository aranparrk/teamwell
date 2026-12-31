package com.teamwell.backend.followupguidance;

import java.time.Instant;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 안내 발송 이력 목록의 한 줄(API-HEALTH-017).
 */
public record FollowUpGuidanceListItemResponse(
        @Schema(description = "알림 ID", example = "1101")
        Long notificationId,

        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "사후관리 상태. 다시 보내기를 할 수 있는지 화면이 판단하는 데 쓴다", example = "IN_PROGRESS")
        FollowUpStatus caseStatus,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "안내 제목", example = "건강검진 사후관리 안내")
        String title,

        @Schema(description = "SENT(한 번이라도 성공), FAILED(성공한 적 없음)", example = "SENT")
        DeliveryStatus deliveryStatus,

        @Schema(description = "첫 성공 시각(UTC). 성공한 적이 없으면 null", nullable = true)
        Instant sentAt,

        @Schema(description = "직원이 처음 연 시각(UTC). 아직 안 열었으면 null", nullable = true)
        Instant readAt,

        @Schema(description = "보낼 때 쓴 초안 ID. 재안내 화면을 여는 데 쓴다", example = "1001", nullable = true)
        Long draftId) {
}
