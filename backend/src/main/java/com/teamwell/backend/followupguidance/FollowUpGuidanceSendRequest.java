package com.teamwell.backend.followupguidance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 사후관리 안내 발송·재안내 요청(API-HEALTH-015).
 */
public record FollowUpGuidanceSendRequest(
        @Schema(description = "보낼 초안 ID. 이 사후관리 건의 검토 완료된 초안이어야 한다", example = "1001")
        @NotNull(message = "보낼 초안을 선택해 주세요.")
        Long draftId,

        // notifications.title이 VARCHAR(200)이다.
        @Schema(description = "안내 제목(1~200자)", example = "건강검진 사후관리 안내")
        @NotBlank(message = "안내 제목을 입력해 주세요.")
        @Size(max = 200, message = "안내 제목은 200자 이내로 입력해 주세요.")
        String title,

        @Schema(description = "병원 검사(추가검진)가 필요한지. 안내 전 건의 첫 발송에서는 필수이고, 이미 관리 중인 건에서는 무시한다",
                example = "true", nullable = true)
        Boolean needsAdditionalExam) {
}
