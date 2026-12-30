package com.teamwell.backend.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** 기업 인사 담당자 대시보드 응답(API-CORP-001). */
public record CorpDashboardResponse(

        @Schema(description = "올해 정기검진 대상자 수. 제외 인원은 빠진다", example = "120")
        long assignmentCount,

        @Schema(description = "수검 완료로 확정된 인원 수", example = "78")
        long completedCount,

        @Schema(description = "미수검 인원 수", example = "30")
        long notExaminedCount,

        @Schema(description = "직원이 수검일을 신고해 담당자 확인을 기다리는 인원 수", example = "12")
        long pendingConfirmationCount,

        @Schema(description = "올해 정기검진 완료율. 대상자가 없으면 null", example = "0.65", nullable = true)
        Double completionRate,

        @Schema(description = "마감일까지 30일 이내인 미수검자")
        List<DueSoonEmployee> dueSoonNotExamined,

        @Schema(description = "최근 알림 발송 시도 결과 5건")
        List<RecentNotification> recentNotifications) {

    public record DueSoonEmployee(
            @Schema(description = "정기검진 대상 ID", example = "501")
            Long assignmentId,

            @Schema(description = "사번", example = "E0001")
            String employeeNo,

            @Schema(description = "임직원 이름", example = "홍길동")
            String employeeName,

            @Schema(description = "정기검진 마감일", example = "2027-01-15")
            LocalDate dueOn) {
    }

    public record RecentNotification(
            @Schema(description = "알림 ID", example = "1101")
            Long notificationId,

            @Schema(description = "알림 제목", example = "정기검진 안내")
            String title,

            @Schema(description = "최근 발송 결과", example = "SENT")
            DeliveryStatus deliveryStatus,

            @Schema(description = "최근 발송 시도 시각(UTC)", example = "2026-12-30T03:00:00Z")
            Instant attemptedAt) {
    }
}
