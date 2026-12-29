package com.teamwell.backend.account;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "계정 권한 변경 결과")
public record AccountRoleChangeResponse(
        @Schema(description = "계정 ID", example = "12") Long accountId,
        @Schema(description = "임직원 ID", example = "31") Long employeeId,
        @Schema(description = "변경된 권한", example = "HEALTH_MANAGER") AccountRole role) {
}
