package com.teamwell.backend.auth;

import java.util.List;

import com.teamwell.backend.auth.RegistrationRequest.SignupProfile;
import com.teamwell.backend.auth.RegistrationRequest.TermConsent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Google 인증 시작 요청(API-AUTH-002). 목적에 따라 필요한 값은 서비스에서 확인한다.
 */
public record GoogleAuthorizationRequest(
        @Schema(description = "Google 인증을 하는 이유", example = "LOGIN")
        @NotNull(message = "Google 인증 목적을 확인해 주세요.")
        GooglePurpose purpose,

        @Schema(description = "SIGNUP·REAFFILIATION만: 본인 인증이나 초대 확인을 마치고 받은 가입 증표", example = "example-signup-token")
        String signupToken,

        @Schema(description = "SIGNUP만: 동의한 약관 목록. Google에 다녀오는 동안 서버가 보관한다")
        List<@NotNull(message = "약관 동의 내용을 확인해 주세요.") @Valid TermConsent> consents,

        @Schema(description = "SIGNUP·REAFFILIATION만: 최초 인사 담당자가 입력한 명부 정보. "
                + "Google에 다녀오는 동안 서버가 보관한다")
        @Valid
        SignupProfile profile,

        @Schema(description = "LINK만: 현재 비밀번호", example = "fake-password-only-for-test")
        String currentPassword) {
}
