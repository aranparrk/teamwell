package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** 검진 독려 발송 이력(API-CORP-019). */
public record CorpExamReminderPageResponse(

        @Schema(description = "검진 독려 발송 이력")
        List<Item> items,

        @Schema(description = "0부터 시작하는 페이지", example = "0")
        int page,

        @Schema(description = "페이지 크기", example = "10")
        int size,

        @Schema(description = "전체 이력 수", example = "25")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "3")
        int totalPages) {

    public record Item(

            @Schema(description = "알림 ID", example = "1201")
            Long notificationId,

            @Schema(description = "검진 대상 ID", example = "501")
            Long assignmentId,

            @Schema(description = "임직원 ID", example = "101")
            Long employeeId,

            @Schema(description = "사번", example = "E0001")
            String employeeNo,

            @Schema(description = "임직원 이름", example = "홍길동")
            String employeeName,

            @Schema(description = "알림 종류", example = "EXAM_REMINDER")
            NotificationType notificationType,

            @Schema(description = "알림 제목", example = "건강검진을 안내드립니다")
            String title,

            @Schema(description = "발송 상태", example = "SENT")
            DeliveryStatus deliveryStatus,

            @Schema(description = "발송 실패 사유. 성공이면 null", nullable = true, example = "알림 전달 실패")
            String failureReason,

            @Schema(description = "임직원이 알림을 읽은 시각(UTC). 읽지 않았으면 null", nullable = true,
                    example = "2026-12-30T03:00:00Z")
            Instant readAt,

            @Schema(description = "자동 발송 여부", example = "false")
            boolean automatic,

            @Schema(description = "발송 시각(UTC)", example = "2026-12-30T03:00:00Z")
            Instant sentAt) {
    }
}
