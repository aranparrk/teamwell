package com.teamwell.backend.auth;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 약관 동의 현황 응답(API-AUTH-021). 약관 본문은 가입 약관 조회(API-AUTH-012)에서 받는다.
 */
public record TermConsentStatusResponse(
        @Schema(description = "필수 약관을 모두 지금 버전으로 동의했는지. false면 다시 동의를 받는다", example = "false")
        boolean allRequiredAgreed,

        @Schema(description = "지금 유효한 약관마다의 동의 상태")
        List<Item> items) {

    public static TermConsentStatusResponse from(List<Item> items) {
        boolean allRequiredAgreed = items.stream().allMatch(item -> item.agreed() || !item.required());
        return new TermConsentStatusResponse(allRequiredAgreed, items);
    }

    public record Item(
            @Schema(description = "약관 종류", example = "SERVICE_TERMS")
            String termCode,

            @Schema(description = "지금 유효한 약관 버전", example = "v0.1")
            String termVersion,

            @Schema(description = "약관 제목", example = "서비스 이용약관")
            String title,

            @Schema(description = "필수 동의 여부", example = "true")
            boolean required,

            @Schema(description = "지금 버전에 동의했는지", example = "true")
            boolean agreed,

            @Schema(description = "지금 버전에 동의한 시각(UTC). 동의하지 않았으면 null", example = "2027-01-15T01:00:00Z",
                    nullable = true)
            Instant agreedAt) {
    }
}
