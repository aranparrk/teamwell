package com.teamwell.backend.followup;

import java.time.Instant;
import java.util.List;

import com.teamwell.backend.examsubmission.JudgmentCode;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 후보 한 명(API-HEALTH-006).
 */
public record FollowUpCandidateResponse(
        @Schema(description = "결과지 ID", example = "501")
        Long submissionId,

        @Schema(description = "검진 건 ID", example = "301")
        Long assignmentId,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "사번", example = "00001")
        String employeeNo,

        @Schema(description = "부서", example = "개발팀", nullable = true)
        String department,

        @Schema(description = "공식 판정(여러 개 가능)", example = "[\"GENERAL_DISEASE_SUSPECTED\"]")
        List<JudgmentCode> judgments,

        @Schema(description = "결과지를 승인한 시각(UTC)", example = "2026-12-17T05:10:00Z")
        Instant approvedAt,

        @Schema(description = "보건 담당자 본인의 결과지인지. 혼자일 때만 true인 후보가 나온다", example = "false")
        boolean ownRecord) {
}
