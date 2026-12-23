package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원가입 응답(API-AUTH-013). 가입만으로 로그인되지는 않으므로 토큰은 없다.
 */
public record RegistrationResponse(
        @Schema(description = "만들어진 계정 ID", example = "101")
        Long accountId,

        @Schema(description = "계정 역할", example = "EMPLOYEE")
        AccountRole role,

        @Schema(description = "가입 유형", example = "EMPLOYEE")
        RegistrationType registrationType,

        @Schema(description = "로그인 화면으로 가야 하는지", example = "true")
        boolean loginRequired) {
}
