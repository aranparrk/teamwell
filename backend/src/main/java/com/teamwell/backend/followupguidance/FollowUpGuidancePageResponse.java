package com.teamwell.backend.followupguidance;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 안내 발송 이력 목록 응답(API-HEALTH-017). 목록 공통 모양에 발송·확인 건수(counts)가 더해진다.
 */
public record FollowUpGuidancePageResponse(
        @Schema(description = "기간 안의 발송·확인 건수. 발송에 성공한 건만 센다. 읽음·발송 상태·검색 조건은 반영하지 않는다")
        Counts counts,

        @Schema(description = "안내 목록. 발송에 실패한 건도 나온다. 결과가 없으면 빈 배열")
        List<FollowUpGuidanceListItemResponse> items,

        @Schema(description = "페이지 번호(0부터 시작)", example = "0")
        int page,

        @Schema(description = "한 페이지 건수", example = "10")
        int size,

        @Schema(description = "조건에 맞는 전체 건수", example = "1")
        long totalCount,

        @Schema(description = "전체 페이지 수", example = "1")
        int totalPages) {

    /** 발송에 성공한 건 기준 건수. */
    public record Counts(
            @Schema(description = "발송 성공 건수", example = "10")
            long sent,

            @Schema(description = "직원이 열어 본 건수", example = "7")
            long read,

            @Schema(description = "아직 안 열어 본 건수", example = "3")
            long unread,

            @Schema(description = "확인율(0~1). 발송 성공이 0건이면 null", example = "0.7", nullable = true)
            Double readRate) {
    }
}
