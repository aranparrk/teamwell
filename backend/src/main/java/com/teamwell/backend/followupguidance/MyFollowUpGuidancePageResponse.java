package com.teamwell.backend.followupguidance;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내가 받은 사후관리 안내 목록 응답(API-EMP-011). 목록 공통 모양(items, page, size, totalCount, totalPages)을 따른다.
 */
public record MyFollowUpGuidancePageResponse(
        @Schema(description = "받은 안내. 없으면 빈 배열")
        List<MyFollowUpGuidanceListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages) {
}
