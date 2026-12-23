package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 가입 인증번호 발송·재발송 요청(API-AUTH-010). 전화번호는 받지 않고 명부 번호로만 보낸다.
 */
public record SmsVerificationRequest(
        @Schema(description = "소속 확인 증표", example = "example-affiliation-token")
        @NotBlank(message = "소속 확인을 먼저 진행해 주세요.")
        String affiliationToken) {
}
