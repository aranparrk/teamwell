package com.teamwell.backend.examassignment;

import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;

@Schema(description = "기업 정기검진 대상")
public record CorpExamAssignmentListItemResponse(
        @Schema(description = "검진 대상 ID", example = "10") Long assignmentId,
        @Schema(description = "임직원 ID", example = "31") Long employeeId,
        @Schema(description = "사번", example = "E0001") String employeeNo,
        @Schema(description = "임직원 이름", example = "홍길동") String employeeName,
        @Schema(description = "부서", example = "인사팀") String department,
        @Schema(description = "직급", example = "대리") String jobTitle,
        @Schema(description = "검진 연도", example = "2027") Short examYear,
        @Schema(description = "검진 종류", example = "REGULAR") ExamType examType,
        @Schema(description = "수검 상태", example = "NOT_EXAMINED") AttendanceStatus attendanceStatus,
        @Schema(description = "임직원이 신고한 검진일", nullable = true, example = "2027-09-12")
        LocalDate reportedExamOn,
        @Schema(description = "수검 완료 시각(UTC)", nullable = true, example = "2027-09-20T01:00:00Z")
        Instant completedAt,
        @Schema(description = "결과지 제출 여부", example = "false") boolean pdfSubmitted,
        @Schema(description = "결과지 검수 상태. 미제출이면 NOT_SUBMITTED", example = "PENDING_REVIEW") CorpExamReviewStatus reviewStatus,
        @Schema(description = "개별 마감일", nullable = true, example = "2027-12-31") LocalDate dueOn) {

    static CorpExamAssignmentListItemResponse from(ExamAssignment assignment, boolean pdfSubmitted,
            CorpExamReviewStatus reviewStatus) {
        Employee employee = assignment.getEmployee();
        return new CorpExamAssignmentListItemResponse(assignment.getId(), employee.getId(), employee.getEmployeeNo(),
                employee.getName(), employee.getDepartment(), employee.getJobTitle(), assignment.getExamYear(),
                assignment.getExamType(), assignment.getAttendanceStatus(), assignment.getReportedExamOn(),
                UtcTimes.toInstant(assignment.getCompletedAt()), pdfSubmitted, reviewStatus, assignment.getDueOn());
    }
}
