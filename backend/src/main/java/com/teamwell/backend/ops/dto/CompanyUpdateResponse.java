package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 기업 정보 수정 결과(API-OPS-009).
 */
public record CompanyUpdateResponse(

        @Schema(description = "기업 식별값", example = "1")
        Long companyId,

        @Schema(description = "기업명", example = "테스트 기업")
        String companyName,

        @Schema(description = "최초 담당자 초대 이메일. 초대 기록이 없으면 null", example = "admin@example.com",
                nullable = true)
        String firstAdminEmail,

        @Schema(description = "초대 상태(NOT_SENT, SENT, FAILED, EXPIRED). 가입을 완료한 기업은 null",
                example = "NOT_SENT", nullable = true)
        String invitationStatus,

        @Schema(description = "최초 담당자 가입 상태(PENDING, COMPLETED)", example = "PENDING")
        String signupStatus
) {}
