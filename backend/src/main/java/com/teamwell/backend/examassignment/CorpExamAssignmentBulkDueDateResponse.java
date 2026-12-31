package com.teamwell.backend.examassignment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "정기검진 공통 마감일 변경 결과")
public record CorpExamAssignmentBulkDueDateResponse(
        @Schema(description = "검진 연도", example = "2027") Integer examYear,
        @Schema(description = "변경한 공통 마감일", example = "2027-12-31") LocalDate dueOn,
        @Schema(description = "마감일을 변경한 대상 수", example = "24") int updatedCount) {
}
