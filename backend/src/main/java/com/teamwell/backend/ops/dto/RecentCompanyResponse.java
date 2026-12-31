package com.teamwell.backend.ops.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 최근 등록 기업 한 줄(API-OPS-003).
 */
public record RecentCompanyResponse(

        @Schema(description = "기업 식별값", example = "1")
        Long companyId,

        @Schema(description = "기업명", example = "테스트 기업")
        String companyName,

        @Schema(description = "기업 등록 일시(UTC)", example = "2026-12-17T09:00:00Z")
        Instant createdAt,

        @Schema(description = "초대 상태(NOT_SENT, SENT, FAILED, EXPIRED). 가입을 완료한 기업은 null",
                example = "SENT", nullable = true)
        String invitationStatus,

        @Schema(description = "최초 담당자 가입 상태(PENDING, COMPLETED)", example = "PENDING")
        String signupStatus
) {}
