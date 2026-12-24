package com.teamwell.backend.dashboard;

import java.time.Instant;
import java.time.LocalDate;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 건강 대시보드 응답(API-EMP-001). 보여 줄 것이 없으면 객체는 null, 개수는 0이다.
 */
public record MyDashboardResponse(
        @Schema(description = "올해 정기검진. 대상으로 지정되지 않았으면 null", nullable = true)
        CurrentExam currentExam,

        @Schema(description = "관리 중인 사후관리 요약")
        FollowUp followUp,

        @Schema(description = "가장 가까운 예정 상담. 없으면 null", nullable = true)
        NextConsultation nextConsultation,

        @Schema(description = "읽지 않은 알림 수(발송에 성공한 알림만)", example = "4")
        long unreadNotificationCount) {

    /** 올해 정기검진. */
    public record CurrentExam(
            @Schema(description = "검진 대상 ID", example = "12")
            Long assignmentId,

            @Schema(description = "수검 상태", example = "NOT_EXAMINED")
            AttendanceStatus attendanceStatus,

            @Schema(description = "제출 기한. 정해지지 않았으면 null", example = "2026-12-31", nullable = true)
            LocalDate dueOn) {
    }

    /** 관리 중인 사후관리 건과 그 건들의 실천 항목 수. 안내 전 건은 세지 않는다. */
    public record FollowUp(
            @Schema(description = "관리 중(IN_PROGRESS)인 사후관리 건수", example = "1")
            int activeCaseCount,

            @Schema(description = "관리 중인 건의 전체 실천 항목 수", example = "3")
            int checklistTotal,

            @Schema(description = "관리 중인 건의 완료한 실천 항목 수", example = "2")
            int checklistCompleted) {
    }

    /** 아직 완료·취소되지 않은 앞으로의 상담. */
    public record NextConsultation(
            @Schema(description = "상담 ID", example = "3")
            Long id,

            @Schema(description = "상담 시각(UTC)", example = "2026-12-22T05:00:00Z")
            Instant scheduledAt,

            @Schema(description = "상담 장소", example = "본사 3층 보건실")
            String location) {
    }
}
