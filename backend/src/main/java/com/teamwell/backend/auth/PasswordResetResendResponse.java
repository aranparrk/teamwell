package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 비밀번호 재설정 인증번호 재발송 응답(API-AUTH-018). 증표가 가짜거나 만료돼도 같은 모양이다.
 */
public record PasswordResetResendResponse(
        @Schema(description = "다음에 다시 보낼 수 있는 시각", example = "2026-12-17T07:31:00Z")
        Instant resendAvailableAt,

        @Schema(description = "계정이 있는지와 관계없이 같은 안내 문구",
                example = "가입된 계정이라면 등록된 휴대전화로 인증번호를 다시 보냈어요.")
        String message) {
}
