package com.teamwell.backend.dev;

import com.teamwell.backend.account.AccountRole;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 개발용 토큰 응답. accessToken을 Swagger Authorize나 Authorization 헤더에 넣어 쓴다.
 */
public record DevTokenResponse(
        @Schema(description = "Access Token(JWT). Authorization: Bearer 뒤에 붙인다.", example = "eyJhbGciOiJIUzI1NiJ9.fake.fake")
        String accessToken,

        @Schema(description = "토큰 주인의 계정 ID", example = "3")
        Long accountId,

        @Schema(description = "토큰 주인의 역할", example = "HEALTH_MANAGER")
        AccountRole role) {
}
