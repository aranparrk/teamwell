package com.teamwell.backend.dev;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 개발용 토큰 요청. 시드 계정의 이메일을 받는다.
 */
public record DevTokenRequest(
        @Schema(description = "토큰을 받을 시드 계정 이메일", example = "health@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email) {
}
