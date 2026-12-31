package com.teamwell.backend.examsubmission;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 검진 결과 상세 응답(API-HEALTH-002). 결과지 한 장의 판정·검사 항목·종합 소견·검수 이력을 담는다.
 */
public record ExamSubmissionDetailResponse(
        @Schema(description = "결과지 ID", example = "501")
        Long submissionId,

        @Schema(description = "검진 건 ID", example = "301")
        Long assignmentId,

        @Schema(description = "직원 정보")
        EmployeeSummary employee,

        @Schema(description = "검진 연도", example = "2026")
        Integer examYear,

        @Schema(description = "검진 종류", example = "REGULAR")
        ExamType examType,

        @Schema(description = "회차", example = "1")
        Integer roundNo,

        @Schema(description = "검진일. 못 읽었으면 null", example = "2026-11-20", nullable = true)
        LocalDate examinedOn,

        @Schema(description = "결과지를 낸 시각(UTC)", example = "2026-12-17T05:00:00Z")
        Instant submittedAt,

        @Schema(description = "이 검진 건의 최신 결과지인지", example = "true")
        boolean latest,

        @Schema(description = "추출 단계", example = "SUCCEEDED")
        ExtractionStatus extractionStatus,

        @Schema(description = "추출 실패 사유 코드", example = "OCR_FAILED", nullable = true)
        String extractionErrorCode,

        @Schema(description = "추출 확인 필요", example = "false")
        boolean needsCheck,

        @Schema(description = "검진기관의 공식 판정(여러 개 가능)", example = "[\"GENERAL_DISEASE_SUSPECTED\"]")
        List<JudgmentCode> judgments,

        @Schema(description = "검사 항목")
        List<ResultItem> items,

        @Schema(description = "종합 소견 원문", example = "예시 소견", nullable = true)
        String overallFinding,

        @Schema(description = "결과지 상태", example = "PENDING_REVIEW")
        ReviewStatus reviewStatus,

        @Schema(description = "검수 이력(오래된 순)")
        List<ReviewEntry> reviews,

        @Schema(description = "가장 최근 반려 알림. 없으면 null", nullable = true)
        RejectionNotice rejectionNotice,

        @Schema(description = "수검 상태(인사 담당자가 정한 값, 읽기 전용)", example = "COMPLETED")
        AttendanceStatus attendanceStatus,

        @Schema(description = "취소되지 않은 사후관리 건 ID. 없으면 null", example = "701", nullable = true)
        Long followUpCaseId,

        @Schema(description = "보건 담당자 본인의 결과지인지", example = "false")
        boolean ownRecord,

        @Schema(description = "true면 본인 결과지인데 다른 보건 담당자가 있어 승인·반려·대상 지정을 할 수 없다",
                example = "false")
        boolean selfHandlingBlocked) {

    /** 직원 정보. */
    public record EmployeeSummary(
            @Schema(description = "직원 ID", example = "101")
            Long employeeId,

            @Schema(description = "사번", example = "E0001")
            String employeeNo,

            @Schema(description = "이름", example = "홍길동")
            String name,

            @Schema(description = "부서", example = "개발팀", nullable = true)
            String department) {
    }

    /** 검사 항목 한 줄. 수치와 문자 값 중 하나는 있다. */
    public record ResultItem(
            @Schema(description = "항목 코드", example = "FBS")
            String itemCode,

            @Schema(description = "항목 이름", example = "공복혈당")
            String itemName,

            @Schema(description = "수치", example = "110", nullable = true)
            BigDecimal numericValue,

            @Schema(description = "문자 값", example = "음성", nullable = true)
            String textValue,

            @Schema(description = "단위", example = "mg/dL", nullable = true)
            String unit,

            @Schema(description = "참고치", example = "70~99", nullable = true)
            String referenceRange) {
    }

    /** 검수 이력 한 줄. */
    public record ReviewEntry(
            @Schema(description = "검수 이력 ID", example = "11")
            Long reviewId,

            @Schema(description = "처리 종류", example = "APPROVED")
            ReviewAction action,

            @Schema(description = "사유", example = "판독 불가", nullable = true)
            String reason,

            @Schema(description = "처리한 사람 이름", example = "김보건", nullable = true)
            String reviewerName,

            @Schema(description = "보건 담당자가 못 읽은 검진일·판정을 직접 입력하고 승인했는지", example = "false")
            boolean examInfoManuallyEntered,

            @Schema(description = "처리 시각(UTC)", example = "2026-12-18T01:00:00Z")
            Instant reviewedAt,

            @Schema(description = "결과지 주인이 직접 처리한 이력인지", example = "false")
            boolean selfHandled) {
    }

    /** 반려 알림 정보. */
    public record RejectionNotice(
            @Schema(description = "알림 ID", example = "901")
            Long notificationId,

            @Schema(description = "발송 결과(SENT, FAILED). 아직 발송 시도가 없으면 null", example = "SENT", nullable = true)
            String deliveryStatus) {
    }
}
