package com.teamwell.backend.auth;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import com.teamwell.backend.account.AccountTermConsent;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 약관 재동의 응답(API-AUTH-022).
 */
public record TermConsentResponse(
        @Schema(description = "저장된 동의 목록. 전에 이미 동의한 약관은 처음 동의한 시각이 나온다")
        List<Item> items) {

    public static TermConsentResponse from(List<AccountTermConsent> consents) {
        return new TermConsentResponse(consents.stream()
                .map(consent -> new Item(
                        consent.getId().termCode(),
                        consent.getId().termVersion(),
                        consent.getAgreedAt().toInstant(ZoneOffset.UTC)))
                .toList());
    }

    public record Item(
            @Schema(description = "약관 종류", example = "SERVICE_TERMS")
            String termCode,

            @Schema(description = "동의한 약관 버전", example = "v0.1")
            String termVersion,

            @Schema(description = "서버가 기록한 동의 시각(UTC)", example = "2027-01-15T01:00:00Z")
            Instant agreedAt) {
    }
}
