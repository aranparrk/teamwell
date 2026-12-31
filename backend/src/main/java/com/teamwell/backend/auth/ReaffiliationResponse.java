package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 새 소속 연결 응답(API-AUTH-016).
 */
public record ReaffiliationResponse(
        @Schema(description = "연결된 기존 계정 ID", example = "101")
        Long accountId,

        @Schema(description = "새 회사에서의 역할", example = "EMPLOYEE")
        AccountRole role,

        @Schema(description = "새 소속 유형", example = "EMPLOYEE")
        RegistrationType registrationType,

        @Schema(description = "로그인 화면으로 가야 하는지. 최초 인사 담당자는 false", example = "true")
        boolean loginRequired,

        @Schema(description = "최초 인사 담당자만: 로그인 정보", nullable = true)
        LoginResponse login) {
}
