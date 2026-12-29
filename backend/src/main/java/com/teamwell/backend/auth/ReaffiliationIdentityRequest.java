package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * 재소속용 본인 확인 요청(API-AUTH-015).
 */
public record ReaffiliationIdentityRequest(
        @Schema(description = "기존 계정의 로그인 이메일", example = "former@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email,

        @Schema(description = "기존 계정의 비밀번호", example = "fake-password-only-for-test")
        @NotEmpty(message = "비밀번호를 입력해 주세요.")
        String password) {
}
