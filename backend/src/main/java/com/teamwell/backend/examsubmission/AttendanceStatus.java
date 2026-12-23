package com.teamwell.backend.examsubmission;

/**
 * 수검 상태(exam_assignments.attendance_status). 인사 담당자가 정하는 값이며 보건 담당자 화면은 읽기만 한다.
 */
public enum AttendanceStatus {
    NOT_EXAMINED,
    PENDING_CONFIRMATION,
    COMPLETED,
    EXCLUDED
}
