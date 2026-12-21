package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * 일반 로그인 요청(API-AUTH-001).
 */
public record LoginRequest(
        @Schema(description = "로그인 이메일", example = "employee1@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email,

        // NotBlank가 아니라 NotEmpty다. 명세가 "공백 포함 입력 그대로 검증"이라 공백도 비밀번호 글자로 본다.
        @Schema(description = "비밀번호 원문", example = "fake-password-only-for-test")
        @NotEmpty(message = "비밀번호를 입력해 주세요.")
        String password) {
}
