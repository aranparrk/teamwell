package com.teamwell.backend.followupdraft;

import java.time.Instant;
import java.util.List;

import com.teamwell.backend.examsubmission.JudgmentCode;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

/**
 * 안내 초안 상세(API-HEALTH-013). 대상자의 판정·소견과 AI 원본, 보건 담당자 수정본, 참고 근거를 함께 준다.
 */
public record FollowUpDraftDetailResponse(
        @Schema(description = "초안 ID", example = "1001")
        Long draftId,

        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "사후관리 상태", example = "PENDING")
        String caseStatus,

        @Schema(description = "근거 결과지의 판정")
        List<JudgmentCode> judgments,

        @Schema(description = "근거 결과지의 종합 소견", example = "예시 소견", nullable = true)
        String overallFinding,

        @Schema(description = "AI 요약", example = "예시 요약", nullable = true)
        String aiSummary,

        @Schema(description = "AI 원본 안내문", example = "예시 안내문")
        String generatedBody,

        @Schema(description = "보건 담당자 수정본. 고치지 않았으면 null", example = "수정한 안내문", nullable = true)
        String editedBody,

        @Schema(description = "참고 근거. 형식은 RAG 설계서를 따른다", type = "array", example = "[]", nullable = true)
        JsonNode sourceReferences,

        @Schema(description = "검토 완료 시각(UTC). 검토 전이면 null", example = "2026-12-17T05:28:00Z", nullable = true)
        Instant reviewedAt,

        @Schema(description = "검토자 이름. 검토 전이면 null", example = "김보건", nullable = true)
        String reviewedByName,

        @Schema(description = "이 초안으로 보낸 안내가 한 번이라도 성공했는지", example = "false")
        boolean sent,

        @Schema(description = "보건 담당자 본인의 건인지", example = "false")
        boolean ownRecord,

        @Schema(description = "true면 본인 건인데 다른 보건 담당자가 있어 처리할 수 없다", example = "false")
        boolean selfHandlingBlocked,

        @Schema(description = "AI(AI 초안) 또는 MANUAL(직접 작성)", example = "AI")
        DraftSource source) {
}
