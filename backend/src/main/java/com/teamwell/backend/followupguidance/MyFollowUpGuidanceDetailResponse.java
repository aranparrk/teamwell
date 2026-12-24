package com.teamwell.backend.followupguidance;

import java.time.Instant;
import java.util.List;

import com.teamwell.backend.followup.FollowUpStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내가 받은 사후관리 안내 상세 응답(API-EMP-012). AI 초안, 지정 사유, 종료 메모는 임직원에게 주지 않는다.
 */
public record MyFollowUpGuidanceDetailResponse(
        @Schema(description = "안내(알림) ID", example = "55")
        Long notificationId,

        @Schema(description = "사후관리 건 ID", example = "7")
        Long caseId,

        @Schema(description = "사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus caseStatus,

        @Schema(description = "제목", example = "사후관리 안내")
        String title,

        @Schema(description = "안내 본문", example = "예시 본문")
        String body,

        @Schema(description = "처음 발송에 성공한 시각(UTC)", example = "2026-12-10T00:00:00Z")
        Instant sentAt,

        @Schema(description = "실천 체크리스트(순서대로). 없으면 빈 배열")
        List<ChecklistItem> checklistItems) {

    /** 실천 항목 하나. */
    public record ChecklistItem(
            @Schema(description = "항목 ID", example = "101")
            Long itemId,

            @Schema(description = "순서", example = "1")
            int sortOrder,

            @Schema(description = "실천 내용", example = "병원 예약하기")
            String text,

            @Schema(description = "완료 시각(UTC). 완료하지 않았으면 null", example = "2026-12-17T07:40:00Z",
                    nullable = true)
            Instant completedAt) {
    }
}
