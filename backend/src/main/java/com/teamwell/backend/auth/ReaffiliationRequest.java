package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/**
 * 새 소속 연결 요청(API-AUTH-016).
 */
public record ReaffiliationRequest(
        @Schema(description = "새 회사의 인증번호 확인이나 초대 링크 확인을 마치고 받은 가입 증표", example = "example-signup-token")
        @NotBlank(message = "새 회사의 소속 확인을 먼저 진행해 주세요.")
        String signupToken,

        @Schema(description = "기존 계정 본인 확인을 마치고 받은 증표", example = "example-account-proof")
        @NotBlank(message = "기존 계정의 본인 확인을 먼저 진행해 주세요.")
        String accountProofToken,

        @Schema(description = "명부에서 비어 있던 정보. 최초 인사 담당자만 보내고 임직원은 보내지 않는다")
        @Valid
        RegistrationRequest.SignupProfile profile) {
}
