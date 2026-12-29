package com.teamwell.backend.examassignment;

import java.time.Instant;
import java.time.LocalDate;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 검진 일정 상세(API-EMP-003). 목록 한 건의 값에 추가검진을 요청한 사후관리 ID와 사진 제출 가능 여부를 더한다.
 */
public record MyExamAssignmentDetailResponse(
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
        Instant completedAt,

        @Schema(description = "추가검진을 요청한 사후관리 ID. 정기검진이면 null", example = "7", nullable = true)
        Long sourceFollowUpCaseId,

        @Schema(description = "결과지를 사진으로도 낼 수 있는지. 서버 설정값", example = "true")
        boolean photoSubmissionEnabled) {

    static MyExamAssignmentDetailResponse from(ExamAssignment assignment, boolean photoSubmissionEnabled) {
        return new MyExamAssignmentDetailResponse(assignment.getId(), assignment.getExamYear().intValue(),
                assignment.getExamType(), assignment.getRoundNo().intValue(), assignment.getScheduledOn(),
                assignment.getDueOn(), assignment.getReportedExamOn(), assignment.getAttendanceStatus(),
                UtcTimes.toInstant(assignment.getCompletedAt()),
                assignment.getSourceFollowUpCaseId(), photoSubmissionEnabled);
    }
}
