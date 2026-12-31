package com.teamwell.backend.ops.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 기업 상세 응답(API-OPS-008).
 */
public record CompanyDetailResponse(

        @Schema(description = "기업 식별값", example = "1")
        Long companyId,

        @Schema(description = "기업명", example = "테스트 기업")
        String companyName,

        @Schema(description = "사업자등록번호(숫자 10자리)", example = "0000000000")
        String businessNumber,

        @Schema(description = "기업코드. 발급 전이면 null", example = "TW-00AA-00AA", nullable = true)
        String companyCode,

        @Schema(description = "최초 담당자 정보. 초대 기록이 없으면 null", nullable = true)
        FirstAdmin firstAdmin,

        @Schema(description = "초대 상태(NOT_SENT, SENT, FAILED, EXPIRED). 가입을 완료한 기업은 null",
                example = "SENT", nullable = true)
        String invitationStatus,

        @Schema(description = "최초 담당자 가입 상태(PENDING, COMPLETED)", example = "PENDING")
        String signupStatus,

        @Schema(description = "기업 등록 일시(UTC)", example = "2026-12-17T09:00:00Z")
        Instant createdAt
) {

    /** 최초 담당자. */
    public record FirstAdmin(

            @Schema(description = "이름", example = "테스트 담당자")
            String name,

            @Schema(description = "초대 이메일", example = "admin@example.com")
            String email,

            @Schema(description = "사번", example = "TEST001")
            String employeeNo
    ) {}
}
