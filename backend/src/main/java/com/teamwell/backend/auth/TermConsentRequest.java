package com.teamwell.backend.auth;

import java.util.List;

import com.teamwell.backend.auth.RegistrationRequest.TermConsent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * 약관 재동의 요청(API-AUTH-022). 동의하는 약관만 보낸다. 동의 시각은 받지 않고 서버가 기록한다.
 */
public record TermConsentRequest(
        @Schema(description = "동의한 약관 목록")
        @NotEmpty(message = "동의할 약관을 선택해 주세요.")
        List<@NotNull(message = "약관 동의 내용을 확인해 주세요.") @Valid TermConsent> consents) {
}
