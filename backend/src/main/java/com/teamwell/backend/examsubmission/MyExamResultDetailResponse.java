package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 검진 결과 상세 응답(API-EMP-009). 추출·검수 내부 정보는 담지 않는다.
 */
public record MyExamResultDetailResponse(
        @Schema(description = "제출 ID", example = "31")
        Long submissionId,

        @Schema(description = "검진 연도", example = "2026")
        int examYear,

        @Schema(description = "검진 종류(REGULAR 정기, ADDITIONAL 추가)", example = "REGULAR")
        ExamType examType,

        @Schema(description = "검진일. 확인되지 않았으면 null", example = "2026-12-15", nullable = true)
        LocalDate examinedOn,

        @Schema(description = "종합 소견 원문. 없으면 null", example = "예시 소견", nullable = true)
        String overallFinding,

        @Schema(description = "검진기관의 공식 판정(여러 개 가능)", example = "[\"NORMAL_B\"]")
        List<JudgmentCode> judgments,

        @Schema(description = "검사 항목. 없으면 빈 배열")
        List<ExamSubmissionDetailResponse.ResultItem> items) {
}
