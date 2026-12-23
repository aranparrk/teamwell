package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 가입 인증번호 확인 응답(API-AUTH-011).
 */
public record SmsVerificationConfirmResponse(
        @Schema(description = "가입을 마칠 때 보낼 증표", example = "example-signup-token")
        String signupToken,

        @Schema(description = "가입 유형", example = "EMPLOYEE")
        RegistrationType registrationType,

        @Schema(description = "가입 증표 만료 시각", example = "2026-12-17T08:00:00Z")
        Instant expiresAt) {
}
