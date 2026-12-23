package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 가입 인증번호 확인 요청(API-AUTH-011).
 */
public record SmsVerificationConfirmRequest(
        @Schema(description = "소속 확인 증표", example = "example-affiliation-token")
        @NotBlank(message = "소속 확인을 먼저 진행해 주세요.")
        String affiliationToken,

        @Schema(description = "인증번호를 보냈을 때 받은 증표", example = "example-verification-token")
        @NotBlank(message = "인증번호를 먼저 받아 주세요.")
        String verificationToken,

        @Schema(description = "문자로 받은 인증번호 6자리", example = "012345")
        @NotNull(message = "인증번호를 입력해 주세요.")
        @Pattern(regexp = "[0-9]{6}", message = "인증번호 6자리를 입력해 주세요.")
        String code) {
}
