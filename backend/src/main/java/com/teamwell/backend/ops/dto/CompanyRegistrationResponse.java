package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CompanyRegistrationResponse(

        @Schema(description = "기업 식별값", example = "1")
        Long companyId,

        @Schema(description = "기업명", example = "테스트 기업")
        String companyName,

        @Schema(description = "초대 이메일 발송 결과", example = "SENT")
        String invitationStatus,

        @Schema(description = "최초 담당자 가입 상태", example = "PENDING")
        String signupStatus,

        @Schema(description = "가입 완료 후 발급되는 기업코드")
        String companyCode

) {}
