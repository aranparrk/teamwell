package com.teamwell.backend.auth;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 이메일·비밀번호 회원가입 요청(API-AUTH-013).
 */
public record RegistrationRequest(
        @Schema(description = "인증번호 확인을 마치고 받은 가입 증표", example = "example-signup-token")
        @NotBlank(message = "본인 인증을 먼저 진행해 주세요.")
        String signupToken,

        @Schema(description = "로그인에 쓸 이메일", example = "employee@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email,

        // 공백도 비밀번호 글자로 본다. 최대 길이는 아주 긴 값으로 해시 계산을 오래 시키는 것을 막는다.
        @Schema(description = "비밀번호. 15자 이상 128자 이하", example = "fake-password-only-for-test")
        @NotNull(message = "비밀번호를 입력해 주세요.")
        @Size(min = 15, max = 128, message = "비밀번호는 15자 이상 128자 이하로 입력해 주세요.")
        String password,

        @Schema(description = "비밀번호 확인", example = "fake-password-only-for-test")
        @NotEmpty(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirmation,

        @Schema(description = "동의한 약관 목록")
        @NotEmpty(message = "필수 약관에 동의해 주세요.")
        List<@NotNull(message = "약관 동의 내용을 확인해 주세요.") @Valid TermConsent> consents) {

    public record TermConsent(
            @Schema(description = "약관 종류", example = "SERVICE_TERMS")
            @NotBlank(message = "약관 종류를 확인해 주세요.")
            String termCode,

            @Schema(description = "동의한 약관 버전", example = "v0.1")
            @NotBlank(message = "약관 버전을 확인해 주세요.")
            String termVersion) {
    }
}
