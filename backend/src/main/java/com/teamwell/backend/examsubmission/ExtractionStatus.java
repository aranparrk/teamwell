package com.teamwell.backend.examsubmission;

/**
 * 결과지 글자 추출 단계(exam_submissions.extraction_status).
 */
public enum ExtractionStatus {
    PENDING,
    PROCESSING,
    SUCCEEDED,
    FAILED;

    /** 추출이 끝났는지(성공이든 실패든). 아직 진행 중이면 false. */
    public boolean isFinished() {
        return this == SUCCEEDED || this == FAILED;
    }
}
