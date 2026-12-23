package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 가입 인증번호 발송·재발송 응답(API-AUTH-010).
 */
public record SmsVerificationResponse(
        @Schema(description = "인증번호를 확인할 때 함께 보낼 증표. 재발송하면 새 값으로 바뀐다.",
                example = "example-verification-token")
        String verificationToken,

        @Schema(description = "인증번호 만료 시각. 재발송해도 처음 발급한 때를 기준으로 한다.", example = "2026-12-17T07:35:00Z")
        Instant expiresAt,

        @Schema(description = "다시 보낼 수 있는 시각", example = "2026-12-17T07:30:30Z")
        Instant resendAvailableAt,

        @Schema(description = "남은 인증번호 확인 횟수", example = "5")
        int remainingAttempts) {
}
