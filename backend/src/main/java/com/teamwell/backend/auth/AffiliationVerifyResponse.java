package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 기업코드·사번 소속 확인 응답(API-AUTH-009).
 */
public record AffiliationVerifyResponse(
        @Schema(description = "소속 확인 증표", example = "example-affiliation-token")
        String affiliationToken,

        @Schema(description = "명부 휴대전화 끝 4자리", example = "0005")
        String phoneLast4,

        @Schema(description = "증표 만료 시각", example = "2026-12-22T08:00:00Z")
        Instant expiresAt) {
}
