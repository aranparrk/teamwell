package com.teamwell.backend.examassignment;

import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ReviewAction;
import com.teamwell.backend.examsubmission.ReviewStatus;

/** 기업 검진 대상 목록의 결과지 상태. */
public enum CorpExamReviewStatus {
    NOT_SUBMITTED,
    EXTRACTING,
    PENDING_REVIEW,
    APPROVED,
    REJECTED;

    static CorpExamReviewStatus from(ExamSubmission submission, ReviewAction latestAction) {
        if (submission == null) {
            return NOT_SUBMITTED;
        }
        return valueOf(ReviewStatus.of(submission.getExtractionStatus(), latestAction).name());
    }
}
