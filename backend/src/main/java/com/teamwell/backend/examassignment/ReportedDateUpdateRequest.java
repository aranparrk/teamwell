package com.teamwell.backend.examassignment;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 검진일 신고 요청(API-EMP-004). 미래 날짜인지는 한국의 오늘을 기준으로 서비스에서 검사한다.
 */
public record ReportedDateUpdateRequest(
        @Schema(description = "검진받은 날짜. 오늘 또는 지난 날짜", example = "2026-12-15")
        @NotNull(message = "검진일을 입력해 주세요.")
        LocalDate examinedOn) {
}
