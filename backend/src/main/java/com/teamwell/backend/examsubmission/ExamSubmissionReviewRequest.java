package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 결과지 승인·반려·승인 취소 요청(API-HEALTH-004).
 * 반려·승인 취소는 사유가 필수이고, 검진일·판정 입력은 승인할 때만 보낼 수 있고, 보낸 값으로 저장한다.
 * 처리 종류에 따라 달라지는 검사는 서비스에서 한다.
 */
public record ExamSubmissionReviewRequest(

        @Schema(description = "처리 종류(APPROVED, REJECTED, APPROVAL_REVOKED)", example = "REJECTED")
        @NotNull(message = "처리 종류를 선택해 주세요.")
        ReviewAction action,

        @Schema(description = "사유. 반려·승인 취소 때 필수(공백만은 안 됨), 최대 500자", example = "글자를 읽을 수 없습니다.",
                nullable = true)
        @Size(max = 500, message = "사유는 500자 이내로 입력해 주세요.")
        String reason,

        @Schema(description = "승인할 때, 못 읽었거나 잘못 읽은 검진일을 입력(YYYY-MM-DD). 없으면 지금 값을 유지", example = "2026-11-20",
                nullable = true)
        LocalDate examinedOn,

        @Schema(description = "승인할 때, 못 읽었거나 잘못 읽은 판정을 입력(판정 코드 전체 목록). 없거나 비면 지금 값을 유지",
                example = "[\"NORMAL_A\"]", nullable = true)
        List<@NotNull(message = "판정 값을 확인해 주세요.") JudgmentCode> judgments) {
}
