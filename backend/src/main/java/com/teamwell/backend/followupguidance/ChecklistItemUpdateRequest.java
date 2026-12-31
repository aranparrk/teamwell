package com.teamwell.backend.followupguidance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 실천 항목 완료·해제 요청(API-EMP-013).
 */
public record ChecklistItemUpdateRequest(
        @Schema(description = "true면 완료, false면 완료 해제", example = "true")
        @NotNull(message = "완료 여부를 선택해 주세요.")
        Boolean completed) {
}
