package com.teamwell.backend.employee;

import java.time.Instant;
import java.time.LocalDate;

import com.teamwell.backend.account.AccountRole;

import io.swagger.v3.oas.annotations.media.Schema;

/** 임직원 퇴사 처리 결과. */
public record EmployeeOffboardingResponse(

        @Schema(description = "퇴사 처리한 임직원 ID", example = "120")
        Long employeeId,

        @Schema(description = "처리할 퇴사일", example = "2026-12-29")
        LocalDate offboardingDate,

        @Schema(description = "소속을 해제한 계정 ID", example = "340")
        Long accountId,

        @Schema(description = "소속 해제 후 계정 역할", example = "EMPLOYEE")
        AccountRole accountRole,

        @Schema(description = "퇴사 사유로 종료한 사후관리 건수", example = "2")
        int closedFollowUpCaseCount,

        @Schema(description = "기업 소속 종료 시각(UTC)", example = "2026-12-29T03:00:00Z")
        Instant endedAt) {
}
