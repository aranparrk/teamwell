package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CompanyValidationResponse(

        @Schema(description = "등록 가능 여부", example = "true")
        boolean valid,

        @Schema(description = "사업자등록번호 사용 가능 여부", example = "true")
        boolean businessNumberAvailable,

        @Schema(description = "검증 결과 안내", example = "등록 가능한 기업입니다.")
        String message

) {}
