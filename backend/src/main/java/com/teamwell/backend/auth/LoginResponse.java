package com.teamwell.backend.auth;

import java.time.Instant;

import com.teamwell.backend.account.AccountRole;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 로그인·토큰 갱신 성공 응답(AUTH 명세 1.4 LoginData, API-AUTH-001·005 공통).
 * Refresh Token은 여기 넣지 않고 HttpOnly 쿠키로만 보낸다.
 */
public record LoginResponse(
        @Schema(description = "Access Token(JWT). Authorization: Bearer 뒤에 붙인다.", example = "eyJhbGciOiJIUzI1NiJ9.fake.fake")
        String accessToken,

        @Schema(description = "토큰 종류. 항상 Bearer", example = "Bearer")
        String tokenType,

        @Schema(description = "Access Token 만료 시각(UTC)", example = "2026-12-17T08:00:00Z")
        Instant expiresAt,

        @Schema(description = "계정 ID", example = "101")
        Long accountId,

        @Schema(description = "계정 역할", example = "EMPLOYEE")
        AccountRole role,

        @Schema(description = "소속 기업 ID. 운영자는 null", example = "15", nullable = true)
        Long companyId,

        @Schema(description = "명부(임직원) ID. 운영자는 null", example = "201", nullable = true)
        Long employeeId) {
}
