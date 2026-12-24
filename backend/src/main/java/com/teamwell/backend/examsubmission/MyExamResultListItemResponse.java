package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 검진 결과 목록의 한 건(API-EMP-008의 items[]).
 */
public record MyExamResultListItemResponse(
        @Schema(description = "제출 ID", example = "31")
        Long submissionId,

        @Schema(description = "검진 연도", example = "2026")
        int examYear,

        @Schema(description = "검진 종류(REGULAR 정기, ADDITIONAL 추가)", example = "REGULAR")
        ExamType examType,

        @Schema(description = "검진일. 확인되지 않았으면 null", example = "2026-12-15", nullable = true)
        LocalDate examinedOn,

        @Schema(description = "검진기관의 공식 판정(여러 개 가능)", example = "[\"NORMAL_B\"]")
        List<JudgmentCode> judgments) {

    static MyExamResultListItemResponse from(ExamSubmission submission, List<JudgmentCode> judgments) {
        ExamAssignment assignment = submission.getExamAssignment();
        return new MyExamResultListItemResponse(submission.getId(), assignment.getExamYear().intValue(),
                assignment.getExamType(), submission.getExaminedOn(), judgments);
    }
}
