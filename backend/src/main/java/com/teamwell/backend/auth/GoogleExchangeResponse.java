package com.teamwell.backend.auth;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Google 인증 결과 교환 응답(API-AUTH-004). 목적과 상태에 해당하는 칸만 채우고 나머지는 null이다.
 */
public record GoogleExchangeResponse(
        @Schema(description = "교환 상태", example = "AUTHENTICATED")
        GoogleExchangeStatus status,

        @Schema(description = "Google 인증을 시작한 이유", example = "LOGIN")
        GooglePurpose purpose,

        @Schema(description = "AUTHENTICATED만: 로그인 정보", nullable = true)
        LoginResponse login,

        @Schema(description = "SIGNUP·REAFFILIATION만: 시작할 때 보낸 가입 증표. 취소·실패해도 이어서 할 수 있게 돌려준다",
                example = "example-signup-token", nullable = true)
        String signupToken,

        @Schema(description = "SIGNUP·REAFFILIATION만: 가입 유형", example = "EMPLOYEE", nullable = true)
        RegistrationType registrationType,

        @Schema(description = "SIGNUP만: 시작할 때 동의한 약관", nullable = true)
        List<RegistrationRequest.TermConsent> consents,

        @Schema(description = "SIGNUP·REAFFILIATION만: 시작할 때 입력한 명부 정보", nullable = true)
        RegistrationRequest.SignupProfile profile,

        @Schema(description = "SIGNUP_VERIFIED만: Google 가입 요청에 그대로 보낼 증표",
                example = "example-google-proof", nullable = true)
        String googleProofToken,

        @Schema(description = "REAFFILIATION_VERIFIED만: 새 소속 연결 요청에 그대로 보낼 증표",
                example = "example-account-proof", nullable = true)
        String accountProofToken) {

    static GoogleExchangeResponse of(GoogleExchangeStatus status, GooglePurpose purpose) {
        return new GoogleExchangeResponse(status, purpose, null, null, null, null, null, null, null);
    }

    static GoogleExchangeResponse authenticated(LoginResponse login) {
        return new GoogleExchangeResponse(
                GoogleExchangeStatus.AUTHENTICATED, GooglePurpose.LOGIN, login, null, null, null, null, null, null);
    }
}
