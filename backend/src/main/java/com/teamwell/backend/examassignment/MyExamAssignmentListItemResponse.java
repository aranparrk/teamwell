package com.teamwell.backend.examassignment;

import java.time.Instant;
import java.time.LocalDate;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 검진 일정 목록의 한 건(API-EMP-002의 items[]).
 */
public record MyExamAssignmentListItemResponse(
        @Schema(description = "검진 대상 ID", example = "12")
        Long assignmentId,

        @Schema(description = "검진 연도", example = "2026")
        int examYear,

        @Schema(description = "검진 종류(REGULAR 정기, ADDITIONAL 추가)", example = "REGULAR")
        ExamType examType,

        @Schema(description = "차수. 정기검진은 항상 1", example = "1")
        int roundNo,

        @Schema(description = "검진 예정일. 정해지지 않았으면 null", example = "2026-12-20", nullable = true)
        LocalDate scheduledOn,

        @Schema(description = "제출 기한. 정해지지 않았으면 null", example = "2026-12-31", nullable = true)
        LocalDate dueOn,

        @Schema(description = "본인이 신고한 검진일. 신고 전이면 null", example = "2026-12-15", nullable = true)
        LocalDate reportedExamOn,

        @Schema(description = "수검 상태", example = "NOT_EXAMINED")
        AttendanceStatus attendanceStatus,

        @Schema(description = "수검 완료 시각(UTC). 완료 전이면 null", example = "2026-12-20T01:00:00Z", nullable = true)
        Instant completedAt) {

    static MyExamAssignmentListItemResponse from(ExamAssignment assignment) {
        return new MyExamAssignmentListItemResponse(assignment.getId(), assignment.getExamYear().intValue(),
                assignment.getExamType(), assignment.getRoundNo().intValue(), assignment.getScheduledOn(),
                assignment.getDueOn(), assignment.getReportedExamOn(), assignment.getAttendanceStatus(),
                UtcTimes.toInstant(assignment.getCompletedAt()));
    }
}
