package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Google 인증 시작 응답(API-AUTH-002).
 */
public record GoogleAuthorizationResponse(
        @Schema(description = "브라우저가 이동할 Google 주소",
                example = "https://accounts.google.com/o/oauth2/v2/auth?state=example")
        String authorizationUrl,

        @Schema(description = "이 시각까지 Google 인증을 마쳐야 한다(UTC)", example = "2026-12-28T08:10:00Z")
        Instant expiresAt) {
}
