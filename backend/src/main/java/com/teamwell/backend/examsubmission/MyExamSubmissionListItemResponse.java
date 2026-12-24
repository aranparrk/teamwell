package com.teamwell.backend.examsubmission;

import java.time.Instant;

import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 제출 이력의 한 줄(API-EMP-006).
 */
public record MyExamSubmissionListItemResponse(
        @Schema(description = "제출 ID", example = "31")
        Long submissionId,

        @Schema(description = "원본 파일명", example = "result.pdf")
        String originalFilename,

        @Schema(description = "제출 시각(UTC)", example = "2026-12-17T07:40:00Z")
        Instant submittedAt,

        @Schema(description = "추출 상태", example = "SUCCEEDED")
        ExtractionStatus extractionStatus,

        @Schema(description = "이 제출의 결과지 상태", example = "REJECTED")
        ReviewStatus reviewStatus) {

    static MyExamSubmissionListItemResponse from(ExamSubmission submission, ReviewAction lastAction) {
        return new MyExamSubmissionListItemResponse(submission.getId(), submission.getOriginalFilename(),
                UtcTimes.toInstant(submission.getSubmittedAt()), submission.getExtractionStatus(),
                ReviewStatus.of(submission.getExtractionStatus(), lastAction));
    }
}
