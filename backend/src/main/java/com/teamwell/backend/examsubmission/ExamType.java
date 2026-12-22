package com.teamwell.backend.examsubmission;

/**
 * 검진 종류(exam_assignments.exam_type). 정기검진은 연 1건, 추가검진은 차수별로 관리한다.
 */
public enum ExamType {
    REGULAR,
    ADDITIONAL
}
