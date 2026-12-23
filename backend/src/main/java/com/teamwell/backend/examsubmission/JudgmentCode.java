package com.teamwell.backend.examsubmission;

/**
 * 검진기관의 공식 판정(exam_submission_judgments.judgment_code). 결과지 한 장에 여러 개가 있을 수 있다.
 */
public enum JudgmentCode {
    NORMAL_A,
    NORMAL_B,
    GENERAL_DISEASE_SUSPECTED,
    HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED,
    UNDER_TREATMENT
}
