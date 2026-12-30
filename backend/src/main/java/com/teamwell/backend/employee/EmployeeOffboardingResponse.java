package com.teamwell.backend.employee;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/** 임직원 퇴사 처리 결과. */
public record EmployeeOffboardingResponse(

        @Schema(description = "퇴사 처리한 임직원 ID", example = "120")
        Long employeeId,

        @Schema(description = "기업 소속 종료 시각(UTC)", example = "2026-12-29T03:00:00")
        LocalDateTime endedAt) {
}
