package com.teamwell.backend.followup;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.examsubmission.ReviewStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 대상 목록의 한 줄(API-HEALTH-008).
 */
public record FollowUpCaseListItemResponse(
        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "직원 이름", example = "홍길동")
        String employeeName,

        @Schema(description = "사번", example = "00001")
        String employeeNo,

        @Schema(description = "부서", example = "개발팀", nullable = true)
        String department,

        @Schema(description = "근거 결과지의 공식 판정", example = "[\"GENERAL_DISEASE_SUSPECTED\"]")
        List<JudgmentCode> judgments,

        @Schema(description = "사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus status,

        @Schema(description = "관리 완료 사유. 닫히지 않았으면 null", example = "CONFIRMED", nullable = true)
        ClosureReason closureReason,

        @Schema(description = "지정 시각(UTC)", example = "2026-12-17T05:20:00Z")
        Instant designatedAt,

        @Schema(description = "마지막 안내 발송 성공 시각(UTC). 보낸 적 없으면 null", example = "2026-12-17T05:30:00Z",
                nullable = true)
        Instant lastSentAt,

        @Schema(description = "가장 최근 추가검진의 결과지 제출 기한. 추가검진이 없으면 null", example = "2027-01-18",
                nullable = true)
        LocalDate additionalExamDueOn,

        @Schema(description = "추가검진 결과지 상태. 아직 제출하지 않았으면 null", example = "PENDING_REVIEW",
                nullable = true)
        ReviewStatus additionalExamReviewStatus) {
}
