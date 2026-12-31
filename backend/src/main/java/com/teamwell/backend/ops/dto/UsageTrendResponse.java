package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 월별 누적 가입자 수 한 달 치(API-OPS-002).
 */
public record UsageTrendResponse(

        @Schema(description = "기준 월(YYYY-MM)", example = "2026-12")
        String yearMonth,

        @Schema(description = "그 달 말일(이번 달은 지금) 기준 누적 가입자 수", example = "135")
        Long registeredAccountCount
) {}
