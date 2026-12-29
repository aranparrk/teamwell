package com.teamwell.backend.account;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "계정 권한 변경 요청")
public record AccountRoleChangeRequest(
        @Schema(description = "변경할 권한", example = "HEALTH_MANAGER")
        @NotNull(message = "변경할 권한을 선택해 주세요.") AccountRole role) {
}
