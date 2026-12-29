package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 로그인 상태 비밀번호 변경 요청(API-AUTH-020). 새 비밀번호 규칙은 가입할 때와 같다.
 */
public record PasswordChangeRequest(
        // 로그인처럼 공백도 비밀번호 글자로 본다.
        @Schema(description = "현재 비밀번호", example = "fake-current-password-for-test")
        @NotEmpty(message = "현재 비밀번호를 입력해 주세요.")
        String currentPassword,

        @Schema(description = "새 비밀번호. 15자 이상 128자 이하, 현재 비밀번호와 달라야 한다", example = "fake-new-password-for-test")
        @NotNull(message = "새 비밀번호를 입력해 주세요.")
        @Size(min = 15, max = 128, message = "비밀번호는 15자 이상 128자 이하로 입력해 주세요.")
        String newPassword,

        @Schema(description = "새 비밀번호 확인", example = "fake-new-password-for-test")
        @NotEmpty(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirmation) {
}
