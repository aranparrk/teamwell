package com.teamwell.backend.followupdraft;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

/**
 * AI 안내 초안 생성 결과(API-HEALTH-011).
 */
public record FollowUpDraftCreateResponse(
        @Schema(description = "초안 ID", example = "1001")
        Long draftId,

        @Schema(description = "AI 요약", example = "예시 요약", nullable = true)
        String aiSummary,

        @Schema(description = "AI 원본 안내문", example = "예시 안내문")
        String generatedBody,

        @Schema(description = "참고 근거. 형식은 RAG 설계서를 따른다", type = "array", example = "[]", nullable = true)
        JsonNode sourceReferences,

        @Schema(description = "초안 생성 시각(UTC)", example = "2026-12-17T05:25:00Z")
        Instant createdAt) {
}
