package com.teamwell.backend.examsubmission;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 검진 결과 목록의 한 줄(API-HEALTH-001). 검진 건마다 가장 나중에 낸 결과지 한 장이다.
 */
public record ExamSubmissionListItemResponse(
        @Schema(description = "최신 결과지 ID", example = "501")
        Long submissionId,

        @Schema(description = "검진 건 ID", example = "301")
        Long assignmentId,

        @Schema(description = "직원 ID", example = "101")
        Long employeeId,

        @Schema(description = "사번", example = "E0001")
        String employeeNo,

        @Schema(description = "이름", example = "홍길동")
        String employeeName,

        @Schema(description = "부서", example = "개발팀", nullable = true)
        String department,

        @Schema(description = "검진 연도", example = "2026")
        Integer examYear,

        @Schema(description = "검진 종류", example = "REGULAR")
        ExamType examType,

        @Schema(description = "회차", example = "1")
        Integer roundNo,

        @Schema(description = "결과지를 낸 시각(UTC)", example = "2026-12-17T05:00:00Z")
        Instant submittedAt,

        @Schema(description = "결과지 상태", example = "PENDING_REVIEW")
        ReviewStatus reviewStatus,

        @Schema(description = "추출 확인 필요(검진일·판정을 기계가 읽지 못했거나 추출 실패)", example = "false")
        boolean needsCheck,

        @Schema(description = "검진기관의 공식 판정(여러 개 가능)", example = "[\"GENERAL_DISEASE_SUSPECTED\"]")
        List<JudgmentCode> judgments) {
}
