package com.teamwell.backend.examsubmission;

import java.time.Instant;

import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 결과지 제출 접수 응답(API-EMP-005). 추출은 접수 뒤에 진행되므로 상태는 항상 PENDING이다.
 */
public record MyExamSubmissionResponse(
        @Schema(description = "제출 ID", example = "31")
        Long submissionId,

        @Schema(description = "검진 대상 ID", example = "12")
        Long assignmentId,

        @Schema(description = "원본 파일명", example = "result.pdf")
        String originalFilename,

        @Schema(description = "파일 크기(바이트)", example = "1842331")
        long fileSizeBytes,

        @Schema(description = "추출 상태", example = "PENDING")
        ExtractionStatus extractionStatus,

        @Schema(description = "제출 시각(UTC)", example = "2026-12-17T07:40:00Z")
        Instant submittedAt) {

    static MyExamSubmissionResponse from(ExamSubmission submission) {
        return new MyExamSubmissionResponse(submission.getId(), submission.getExamAssignment().getId(),
                submission.getOriginalFilename(), submission.getFileSizeBytes(), submission.getExtractionStatus(),
                UtcTimes.toInstant(submission.getSubmittedAt()));
    }
}
