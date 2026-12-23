package com.teamwell.backend.followup;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 대상 목록 응답(API-HEALTH-008). 목록 공통 모양에 상태별 건수(counts)가 더해진다.
 */
public record FollowUpCasePageResponse(
        @Schema(description = "상태별 건수. 검색·상태·판정 조건과 상관없이 그 검진 연도의 취소 제외 건수")
        Counts counts,

        @Schema(description = "사후관리 대상 목록. 결과가 없으면 빈 배열")
        List<FollowUpCaseListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages) {

    /** 상태별 건수. */
    public record Counts(
            @Schema(description = "안내 전", example = "3")
            long pending,

            @Schema(description = "관리 중", example = "10")
            long inProgress,

            @Schema(description = "관리 완료", example = "5")
            long completed) {
    }
}
