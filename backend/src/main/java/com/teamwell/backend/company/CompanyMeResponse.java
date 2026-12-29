package com.teamwell.backend.company;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 소속 기업 정보 응답")
public record CompanyMeResponse(

        @Schema(description = "기업 ID", example = "3001")
        Long companyId,

        @Schema(description = "기업 코드", example = "TW-12AB-34CD")
        String companyCode,

        @Schema(description = "기업명", example = "TeamWell 테스트 기업")
        String companyName

) {
}