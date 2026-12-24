package com.teamwell.backend.ops.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record InvitationSendResponse(

        @Schema(description = "기업 식별값", example = "1")
        Long companyId,

        @Schema(description = "초대 이메일 발송 결과", example = "SENT")
        String invitationStatus,

        @Schema(description = "발송 성공 일시(UTC)", example = "2026-12-18T00:00:00Z")
        Instant sentAt
) {}
