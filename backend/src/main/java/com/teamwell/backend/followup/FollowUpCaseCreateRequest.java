package com.teamwell.backend.followup;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 사후관리 대상 지정 요청(API-HEALTH-007).
 */
public record FollowUpCaseCreateRequest(
        @Schema(description = "근거 결과지 ID", example = "501")
        @NotNull(message = "근거 결과지를 선택해 주세요.")
        Long submissionId,

        // follow_up_cases.designation_reason은 TEXT지만 명세가 500자로 정했다(API-HEALTH-007).
        @Schema(description = "지정 사유(최대 500자)", example = "공복혈당 질환의심 판정")
        @NotBlank(message = "지정 사유를 입력해 주세요.")
        @Size(max = 500, message = "지정 사유는 500자 이내로 입력해 주세요.")
        String designationReason,

        @Schema(description = "담당자 계정 ID. 같은 기업 보건 담당자여야 하며 비우면 지정한 사람이 맡는다", example = "11",
                nullable = true)
        Long assignedToAccountId) {
}
