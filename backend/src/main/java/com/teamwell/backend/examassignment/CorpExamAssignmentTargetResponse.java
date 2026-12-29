package com.teamwell.backend.examassignment;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "정기검진 대상 지정 결과")
public record CorpExamAssignmentTargetResponse(
        @Schema(description = "요청한 대상 수", example = "22") int requestedCount,
        @Schema(description = "새로 추가한 대상 수", example = "18") int createdCount,
        @Schema(description = "이미 지정되어 건너뛴 직원 수", example = "4") int skippedCount,
        @Schema(description = "검진 연도", example = "2026") int examYear) {
}
