package com.teamwell.backend.dashboard;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 보건관리 대시보드 응답(API-HEALTH-005). 퇴사한 직원은 모든 숫자에서 빠진다.
 */
public record HealthDashboardResponse(
        @Schema(description = "정기검진 대상 수(미제출 포함)", example = "120")
        long assignmentCount,

        @Schema(description = "결과지 미제출 수(정기검진 기준)", example = "30")
        long notSubmittedCount,

        @Schema(description = "검수 대기 수", example = "8")
        long pendingReviewCount,

        @Schema(description = "추출 확인 필요 수", example = "2")
        long needsCheckCount,

        @Schema(description = "사후관리 상태별 건수(취소 제외)")
        FollowUp followUp,

        @Schema(description = "관리 완료율. 관리 완료 ÷ 사후관리 대상 전체(취소 제외). 대상이 0건이면 null",
                example = "0.2778", nullable = true)
        Double completionRate,

        @Schema(description = "발송에 한 번도 성공하지 않은 초안 수(안내 전·관리 중 건만)", example = "4")
        long unsentDraftCount,

        @Schema(description = "안내를 처음 보낸 지 7일이 지나도 열지 않은 사후관리 안내 수", example = "1")
        long unreadOver7DaysCount,

        @Schema(description = "최근 발송한 안내 5건")
        List<RecentGuidance> recentGuidances) {

    /** 사후관리 상태별 건수. */
    public record FollowUp(
            @Schema(description = "안내 전", example = "3")
            long pending,

            @Schema(description = "관리 중", example = "10")
            long inProgress,

            @Schema(description = "관리 완료", example = "5")
            long completed) {
    }

    /** 최근 발송한 안내 한 건. */
    public record RecentGuidance(
            @Schema(description = "알림 ID", example = "1101")
            Long notificationId,

            @Schema(description = "받은 직원 이름", example = "홍길동")
            String employeeName,

            @Schema(description = "안내 제목", example = "건강검진 사후관리 안내")
            String title,

            @Schema(description = "처음 발송에 성공한 시각(UTC)", example = "2026-12-17T05:30:00Z")
            Instant sentAt,

            @Schema(description = "직원이 연 시각(UTC). 아직이면 null", example = "2026-12-18T01:00:00Z", nullable = true)
            Instant readAt) {
    }
}
