package com.teamwell.backend.auth;

import java.util.List;

import com.teamwell.backend.auth.RegistrationRequest.SignupProfile;
import com.teamwell.backend.auth.RegistrationRequest.TermConsent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/**
 * Google 회원가입 요청(API-AUTH-014). 이메일은 받지 않고 Google이 확인해 준 값을 쓴다.
 */
public record GoogleRegistrationRequest(
        @Schema(description = "인증번호 확인이나 초대 링크 확인을 마치고 받은 가입 증표", example = "example-signup-token")
        @NotBlank(message = "본인 인증을 먼저 진행해 주세요.")
        String signupToken,

        @Schema(description = "Google 인증 결과로 받은 증표", example = "example-google-proof")
        @NotBlank(message = "Google 인증을 먼저 진행해 주세요.")
        String googleProofToken,

        @Schema(description = "동의한 약관 목록")
        @NotEmpty(message = "필수 약관에 동의해 주세요.")
        List<@NotNull(message = "약관 동의 내용을 확인해 주세요.") @Valid TermConsent> consents,

        @Schema(description = "명부에서 비어 있던 정보. 최초 인사 담당자만 보내고 임직원은 보내지 않는다")
        @Valid
        SignupProfile profile) {
}
