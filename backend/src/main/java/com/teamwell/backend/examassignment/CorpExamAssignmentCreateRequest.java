package com.teamwell.backend.examassignment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "정기검진 대상 지정 요청")
public record CorpExamAssignmentCreateRequest(
        @Schema(description = "검진 연도", example = "2027")
        @NotNull(message = "검진 연도를 입력해 주세요.")
        @Min(value = 1, message = "검진 연도를 확인해 주세요.")
        @Max(value = 32767, message = "검진 연도를 확인해 주세요.")
        Integer examYear,

        @Schema(description = "공통 마감일", example = "2027-12-31")
        @NotNull(message = "마감일을 입력해 주세요.")
        LocalDate dueOn,

        @Schema(description = "대상 임직원 ID 목록", example = "[31, 32]")
        @NotEmpty(message = "검진 대상 임직원을 한 명 이상 선택해 주세요.")
        List<@NotNull(message = "임직원 ID를 확인해 주세요.") @Positive(message = "임직원 ID를 확인해 주세요.") Long> employeeIds) {
}
