package com.teamwell.backend.employee;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** 임직원 퇴사 처리 요청. */
public record EmployeeOffboardingRequest(

        @Schema(description = "퇴사일", example = "2026-12-29")
        @NotNull(message = "퇴사일을 입력해 주세요.")
        LocalDate offboardingDate) {
}
