package com.teamwell.backend.auth;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 재소속용 본인 확인 응답(API-AUTH-015). 로그인 토큰이 아니라 새 소속 연결에만 쓰는 증표를 준다.
 */
public record ReaffiliationIdentityResponse(
        @Schema(description = "새 소속 연결 요청에 그대로 보낼 증표", example = "example-account-proof")
        String accountProofToken,

        @Schema(description = "증표 만료 시각(UTC)", example = "2026-12-17T08:00:00Z")
        Instant expiresAt) {
}
