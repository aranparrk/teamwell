package com.teamwell.backend.examassignment;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 검진 일정 목록 응답(API-EMP-002). 목록 공통 모양(items, page, size, totalCount, totalPages)을 따른다.
 */
public record MyExamAssignmentPageResponse(
        @Schema(description = "검진 일정 목록. 일정이 없으면 빈 배열")
        List<MyExamAssignmentListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages) {
}
