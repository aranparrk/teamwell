package com.teamwell.backend.examsubmission;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 이전 직장 검진 결과 목록의 한 건(API-EMP-010의 items[]).
 */
public record MyPreviousExamResultListItemResponse(
        @Schema(description = "제출 ID", example = "8")
        Long submissionId,

        @Schema(description = "이전 회사명", example = "(주)예시")
        String companyName,

        @Schema(description = "이전 회사의 소속이 끝난 시각(UTC)", example = "2025-06-30T09:00:00Z")
        Instant employmentEndedAt,

        @Schema(description = "검진 연도", example = "2024")
        int examYear,

        @Schema(description = "검진일. 확인되지 않았으면 null", example = "2024-10-02", nullable = true)
        LocalDate examinedOn,

        @Schema(description = "검진기관의 공식 판정(여러 개 가능)", example = "[\"NORMAL_A\"]")
        List<JudgmentCode> judgments) {
}
