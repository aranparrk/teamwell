package com.teamwell.backend.notification;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내가 받은 알림 한 건(API-COMMON-001).
 */
public record NotificationResponse(
        @Schema(description = "알림 ID", example = "1101")
        Long notificationId,

        @Schema(description = "알림 종류", example = "EXAM_REJECTED")
        NotificationType type,

        @Schema(description = "제목", example = "결과지를 다시 제출해 주세요(예시)")
        String title,

        @Schema(description = "본문", example = "예시 본문입니다.")
        String body,

        @Schema(description = "보낸 담당자 이름. 시스템이 자동으로 보냈으면 null", example = "테스트담당자")
        String senderName,

        @Schema(description = "보낸 담당자 부서. 명부에 부서가 없거나 자동으로 보냈으면 null", example = "예시부서")
        String senderDepartment,

        @Schema(description = "처음 발송에 성공한 시각(UTC)", example = "2026-12-17T05:30:00Z")
        Instant sentAt,

        @Schema(description = "처음 읽은 시각(UTC). 안 읽었으면 null", example = "2026-12-18T00:10:00Z")
        Instant readAt,

        @Schema(description = "연결된 검진 건 ID. 사후관리 알림이면 null", example = "301")
        Long examAssignmentId,

        @Schema(description = "연결된 사후관리 건 ID. 검진 알림이면 null", example = "901")
        Long followUpCaseId) {
}
