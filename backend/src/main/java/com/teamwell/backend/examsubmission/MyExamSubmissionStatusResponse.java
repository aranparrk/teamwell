package com.teamwell.backend.examsubmission;

import java.time.Instant;

import com.teamwell.backend.followup.UtcTimes;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 제출 한 건의 추출·검수 상태 응답(API-EMP-007). 검수한 사람은 알려 주지 않는다.
 */
public record MyExamSubmissionStatusResponse(
        @Schema(description = "제출 ID", example = "31")
        Long submissionId,

        @Schema(description = "추출 단계")
        Extraction extraction,

        @Schema(description = "검수 상태")
        Review review) {

    public record Extraction(
            @Schema(description = "추출 상태", example = "SUCCEEDED")
            ExtractionStatus status,

            @Schema(description = "실패 코드. 실패가 아니면 null", example = "UNREADABLE")
            String errorCode,

            @Schema(description = "추출 시각(UTC). 끝나기 전에는 null", example = "2026-12-17T07:41:12Z")
            Instant extractedAt) {
    }

    public record Review(
            @Schema(description = "결과지 상태", example = "REJECTED")
            ReviewStatus status,

            @Schema(description = "가장 최근 검수 처리. 이력이 없으면 null", example = "REJECTED")
            ReviewAction lastAction,

            @Schema(description = "반려·승인 취소 사유. 그 밖에는 null", example = "2페이지 누락")
            String reason,

            @Schema(description = "검수 시각(UTC). 이력이 없으면 null", example = "2026-12-18T01:05:00Z")
            Instant reviewedAt) {
    }

    static MyExamSubmissionStatusResponse from(ExamSubmission submission, ExamSubmissionReview latest) {
        ReviewAction lastAction = latest == null ? null : latest.getAction();
        // 승인한 줄의 사유는 임직원에게 보일 값이 아니다.
        String reason = latest == null || lastAction == ReviewAction.APPROVED ? null : latest.getReason();
        // 성공한 건의 코드는 보건 담당자가 이름을 확인하라는 표시라 임직원에게 보이지 않는다.
        String errorCode = submission.getExtractionStatus() == ExtractionStatus.FAILED
                ? submission.getExtractionErrorCode() : null;
        return new MyExamSubmissionStatusResponse(submission.getId(),
                new Extraction(submission.getExtractionStatus(), errorCode,
                        UtcTimes.toInstant(submission.getExtractedAt())),
                new Review(ReviewStatus.of(submission.getExtractionStatus(), lastAction), lastAction, reason,
                        latest == null ? null : UtcTimes.toInstant(latest.getReviewedAt())));
    }
}
