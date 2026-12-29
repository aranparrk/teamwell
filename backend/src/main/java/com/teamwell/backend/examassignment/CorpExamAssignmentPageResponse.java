package com.teamwell.backend.examassignment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "기업 정기검진 대상 페이지")
public record CorpExamAssignmentPageResponse(
        @Schema(description = "검진 대상 목록") List<CorpExamAssignmentListItemResponse> items,
        @Schema(description = "0부터 시작하는 페이지", example = "0") int page,
        @Schema(description = "페이지 크기", example = "20") int size,
        @Schema(description = "전체 대상 수", example = "57") long totalCount,
        @Schema(description = "전체 페이지 수", example = "3") int totalPages) {
}
