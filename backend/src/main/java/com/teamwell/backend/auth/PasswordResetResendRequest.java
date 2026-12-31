package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 비밀번호 재설정 인증번호 재발송 요청(API-AUTH-018).
 */
public record PasswordResetResendRequest(
        @Schema(description = "재설정을 요청하고 받은 증표", example = "example-reset-token")
        @NotBlank(message = "인증번호를 먼저 받아 주세요.")
        String resetToken) {
}
