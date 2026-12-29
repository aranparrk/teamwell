package com.teamwell.backend.employee;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "임직원 목록 페이지 응답")
public record EmployeePageResponse(
        @Schema(description = "현재 페이지의 임직원 항목")
        List<EmployeeResponse> items,
        @Schema(description = "0부터 시작하는 페이지 번호", example = "0")
        int page,
        @Schema(description = "페이지당 항목 수", example = "10")
        int size,
        @Schema(description = "조건에 맞는 전체 임직원 수", example = "25")
        long totalCount,
        @Schema(description = "전체 페이지 수", example = "3")
        int totalPages) {
}
