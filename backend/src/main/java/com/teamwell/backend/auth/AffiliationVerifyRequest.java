package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 기업코드·사번 소속 확인 요청(API-AUTH-009).
 */
public record AffiliationVerifyRequest(
        @Schema(description = "기업코드", example = "TW-0000-TEST")
        @NotBlank(message = "기업코드를 입력해 주세요.")
        @Size(max = 32, message = "기업코드는 32자 이하로 입력해 주세요.")
        String companyCode,

        @Schema(description = "사번", example = "TEST-0005")
        @NotBlank(message = "사번을 입력해 주세요.")
        @Size(max = 50, message = "사번은 50자 이하로 입력해 주세요.")
        String employeeNo) {
}
