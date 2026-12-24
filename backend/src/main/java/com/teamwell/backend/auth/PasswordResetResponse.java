package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 비밀번호 재설정 요청 응답(API-AUTH-017). 계정이 없거나 대상이 아니어도 같은 모양이다.
 */
public record PasswordResetResponse(
        @Schema(description = "재발송과 완료 때 함께 보낼 재설정 증표", example = "example-reset-token")
        String resetToken,

        @Schema(description = "인증번호 입력 마감 시각", example = "2026-12-17T07:35:00Z")
        Instant expiresAt,

        @Schema(description = "다시 보낼 수 있는 시각", example = "2026-12-17T07:30:30Z")
        Instant resendAvailableAt,

        @Schema(description = "계정이 있는지와 관계없이 같은 안내 문구",
                example = "가입된 계정이라면 등록된 휴대전화로 인증번호를 보냈어요.")
        String message) {
}
