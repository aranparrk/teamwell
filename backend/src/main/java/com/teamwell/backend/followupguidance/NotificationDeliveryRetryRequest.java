package com.teamwell.backend.followupguidance;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 발송 실패 알림 다시 보내기 요청(API-HEALTH-016). 요청 본문은 없어도 된다.
 */
public record NotificationDeliveryRetryRequest(
        @Schema(description = "병원 검사가 필요한지. 안내 전 건의 사후관리 안내일 때만 필수(실패한 첫 발송의 값은 저장되지 않음)",
                example = "true", nullable = true)
        Boolean needsAdditionalExam) {
}
