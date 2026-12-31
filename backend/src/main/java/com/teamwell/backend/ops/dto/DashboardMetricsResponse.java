package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 운영 대시보드 지표(API-OPS-001).
 */
public record DashboardMetricsResponse(

        @Schema(description = "전체 등록 기업 수", example = "120")
        Long totalCompanies,

        @Schema(description = "초대 링크가 유효하고 최초 담당자가 아직 가입하지 않은 기업 수", example = "15")
        Long pendingCompanies,

        @Schema(description = "초대 미발송·발송 실패·링크 만료로 조치가 필요한 기업 수", example = "8")
        Long actionRequiredCompanies
) {}
