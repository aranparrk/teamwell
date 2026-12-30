package com.teamwell.backend.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** 기업 인사 담당자 대시보드 응답(API-CORP-001). */
public record CorpDashboardResponse(

        @Schema(description = "조회한 검진 연도", example = "2026")
        int examYear,

        @Schema(description = "재직 중인 전체 임직원 수", example = "130")
        long totalEmployeeCount,

        @Schema(description = "올해 정기검진 대상자 수. 제외 인원은 빠진다", example = "120")
        long examTargetCount,

        @Schema(description = "수검 완료로 확정된 인원 수", example = "78")
        long completedCount,

        @Schema(description = "미수검 인원 수", example = "30")
        long notExaminedCount,

        @Schema(description = "직원이 수검일을 신고해 담당자 확인을 기다리는 인원 수", example = "12")
        long pendingConfirmationCount,

        @Schema(description = "정기검진 대상 중 수검 완료 비율(%). 대상자가 없으면 null", example = "65.0", nullable = true)
        Double completionRate,

        @Schema(description = "제외 처리된 올해 정기검진 인원 수", example = "4")
        long excludedCount,

        @Schema(description = "마감일까지 30일 이내인 미수검자")
        List<DueSoonEmployee> dueSoon,

        @Schema(description = "최근 알림 발송 시도 결과 5건")
        List<RecentNotification> recentNotifications) {

    public record DueSoonEmployee(
            @Schema(description = "정기검진 대상 ID", example = "501")
            Long assignmentId,

            @Schema(description = "임직원 ID", example = "101")
            Long employeeId,

            @Schema(description = "사번", example = "E0001")
            String employeeNo,

            @Schema(description = "임직원 이름", example = "홍길동")
            String employeeName,

            @Schema(description = "부서", example = "기획팀", nullable = true)
            String department,

            @Schema(description = "정기검진 마감일", example = "2027-01-15")
            LocalDate dueOn,

            @Schema(description = "마감일까지 남은 날짜", example = "16")
            long daysLeft) {
    }

    public record RecentNotification(
            @Schema(description = "알림 ID", example = "1101")
            Long notificationId,

            @Schema(description = "알림 제목", example = "정기검진 안내")
            String title,

            @Schema(description = "알림 받는 임직원 이름", example = "홍길동")
            String employeeName,

            @Schema(description = "최근 발송 결과", example = "SENT")
            DeliveryStatus deliveryStatus,

            @Schema(description = "최근 발송 시각(UTC)", example = "2026-12-30T03:00:00Z")
            Instant sentAt,

            @Schema(description = "임직원이 알림을 읽은 시각(UTC). 읽지 않았으면 null", nullable = true)
            Instant readAt) {
    }
}
