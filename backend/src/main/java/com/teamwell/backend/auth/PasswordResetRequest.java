package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 재설정 요청(API-AUTH-017). 이메일은 계정을 찾는 데만 쓰고, 인증번호는 명부 휴대전화로 보낸다.
 */
public record PasswordResetRequest(
        @Schema(description = "로그인 이메일", example = "employee1@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email) {
}
