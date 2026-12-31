package com.teamwell.backend.examassignment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

public record CorpExamAssignmentBulkDueDateRequest(
        @Schema(description = "검진 연도", example = "2027")
        @NotNull(message = "검진 연도를 입력해 주세요.")
        @Min(value = 1900, message = "검진 연도를 확인해 주세요.")
        @Max(value = 32767, message = "검진 연도를 확인해 주세요.")
        Integer examYear,
        @Schema(description = "공통 마감일", example = "2027-12-31")
        @NotNull(message = "마감일을 입력해 주세요.")
        LocalDate dueOn,
        @Schema(description = "일괄 변경에서 제외할 검진 대상 ID", example = "[12, 13]")
        List<@NotNull(message = "검진 대상 ID를 확인해 주세요.") @Positive(message = "검진 대상 ID를 확인해 주세요.") Long> excludeAssignmentIds) {
}
