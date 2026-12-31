package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 재설정 완료 요청(API-AUTH-019). 새 비밀번호 규칙은 가입할 때와 같다.
 */
public record PasswordResetCompleteRequest(
        @Schema(description = "재설정을 요청하고 받은 증표", example = "example-reset-token")
        @NotBlank(message = "인증번호를 먼저 받아 주세요.")
        String resetToken,

        @Schema(description = "문자로 받은 인증번호 6자리", example = "012345")
        @NotNull(message = "인증번호를 입력해 주세요.")
        @Pattern(regexp = "[0-9]{6}", message = "인증번호 6자리를 입력해 주세요.")
        String smsCode,

        @Schema(description = "새 비밀번호. 15자 이상 128자 이하", example = "fake-password-only-for-test")
        @NotNull(message = "비밀번호를 입력해 주세요.")
        @Size(min = 15, max = 128, message = "비밀번호는 15자 이상 128자 이하로 입력해 주세요.")
        String newPassword,

        @Schema(description = "새 비밀번호 확인", example = "fake-password-only-for-test")
        @NotEmpty(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirmation) {
}
