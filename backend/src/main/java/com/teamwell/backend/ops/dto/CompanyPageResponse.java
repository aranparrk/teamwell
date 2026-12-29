package com.teamwell.backend.ops.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 기업 목록 응답(API-OPS-007).
 */
public record CompanyPageResponse(

        @Schema(description = "기업 목록. 결과가 없으면 빈 배열")
        List<CompanyListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages
) {}
