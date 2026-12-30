package com.teamwell.backend.account;

import io.swagger.v3.oas.annotations.media.Schema;

/** 인사 담당자 권한 이관 결과. */
public record AccountAdminTransferResponse(

        @Schema(description = "기존 인사 담당자 계정 ID", example = "11")
        Long previousAdminAccountId,

        @Schema(description = "새 인사 담당자 계정 ID", example = "12")
        Long newAdminAccountId,

        @Schema(description = "기존 담당자의 이관 후 역할", example = "EMPLOYEE")
        AccountRole previousRole,

        @Schema(description = "후임자의 이관 후 역할", example = "COMPANY_ADMIN")
        AccountRole newRole) {
}
