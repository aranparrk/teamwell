package com.teamwell.backend.examsubmission;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 제출 이력 응답(API-EMP-006). 목록 공통 모양(items, page, size, totalCount, totalPages)을 따른다.
 */
public record MyExamSubmissionPageResponse(
        @Schema(description = "제출 이력. 제출이 없으면 빈 배열")
        List<MyExamSubmissionListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages) {
}
