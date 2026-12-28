package com.teamwell.backend.examassignment;

import java.time.LocalDate;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 검진일 신고 결과(API-EMP-004).
 */
public record ReportedDateUpdateResponse(
        @Schema(description = "검진 대상 ID", example = "12")
        Long assignmentId,

        @Schema(description = "신고한 검진일", example = "2026-12-15")
        LocalDate reportedExamOn,

        @Schema(description = "수검 상태. 신고하면 항상 PENDING_CONFIRMATION", example = "PENDING_CONFIRMATION")
        AttendanceStatus attendanceStatus) {
}
