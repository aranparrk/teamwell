package com.teamwell.backend.followup;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.examsubmission.ExamSubmissionDetailResponse;
import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.examsubmission.ReviewStatus;
import com.teamwell.backend.followupdraft.DraftSource;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 사후관리 대상 상세 응답(API-HEALTH-009). 판정·검사 항목·종합 소견은 검진 결과 상세(API-HEALTH-002)와 같은 모양이다.
 */
public record FollowUpCaseDetailResponse(
        @Schema(description = "사후관리 건 ID", example = "901")
        Long caseId,

        @Schema(description = "근거 결과지 ID", example = "501")
        Long submissionId,

        @Schema(description = "사후관리 상태", example = "IN_PROGRESS")
        FollowUpStatus status,

        @Schema(description = "관리 완료 사유", example = "CONFIRMED", nullable = true)
        ClosureReason closureReason,

        @Schema(description = "관리 완료 메모", example = "확진검사 결과 확인", nullable = true)
        String closureNote,

        @Schema(description = "지정 사유", example = "공복혈당 질환의심 판정", nullable = true)
        String designationReason,

        @Schema(description = "지정 시각(UTC)", example = "2026-12-17T05:20:00Z")
        Instant designatedAt,

        @Schema(description = "관리 완료 시각(UTC)", example = "2026-12-20T05:20:00Z", nullable = true)
        Instant completedAt,

        @Schema(description = "지정 취소 시각(UTC)", example = "2026-12-18T05:20:00Z", nullable = true)
        Instant canceledAt,

        @Schema(description = "지정한 사람 이름", example = "김보건", nullable = true)
        String designatedByName,

        @Schema(description = "담당자 이름", example = "김보건", nullable = true)
        String assignedToName,

        @Schema(description = "직원 정보")
        ExamSubmissionDetailResponse.EmployeeSummary employee,

        @Schema(description = "근거 결과지의 공식 판정", example = "[\"GENERAL_DISEASE_SUSPECTED\"]")
        List<JudgmentCode> judgments,

        @Schema(description = "검사 항목")
        List<ExamSubmissionDetailResponse.ResultItem> items,

        @Schema(description = "종합 소견 원문", example = "예시 소견", nullable = true)
        String overallFinding,

        @Schema(description = "안내문 초안 목록(오래된 순)")
        List<Draft> drafts,

        @Schema(description = "보낸 안내 목록(오래된 순)")
        List<Guidance> guidances,

        @Schema(description = "추가검진 목록(차수 순)")
        List<AdditionalExam> additionalExams,

        @Schema(description = "상담 일정 목록(일정 순)")
        List<Consultation> consultations,

        @Schema(description = "임직원 체크리스트(순서대로)")
        List<ChecklistItem> checklistItems,

        @Schema(description = "보건 담당자 본인의 결과지인지", example = "false")
        boolean ownRecord,

        @Schema(description = "true면 본인 건인데 다른 보건 담당자가 있어 처리할 수 없다", example = "false")
        boolean selfHandlingBlocked,

        @Schema(description = "대상 본인이 지정·검토·발송·상담·취소 중 하나라도 직접 처리한 기록이 있는지",
                example = "false")
        boolean selfHandled) {

    /** 안내문 초안. */
    public record Draft(
            @Schema(description = "초안 ID", example = "1001")
            Long draftId,

            @Schema(description = "만든 시각(UTC)", example = "2026-12-17T05:25:00Z")
            Instant createdAt,

            @Schema(description = "검토 완료 시각(UTC). 아직이면 null", example = "2026-12-17T05:28:00Z", nullable = true)
            Instant reviewedAt,

            @Schema(description = "이 초안으로 발송에 성공한 적이 있는지", example = "true")
            boolean sent,

            @Schema(description = "AI(AI 초안) 또는 MANUAL(직접 작성)", example = "AI")
            DraftSource source) {
    }

    /** 임직원에게 보낸 안내. */
    public record Guidance(
            @Schema(description = "알림 ID", example = "1101")
            Long notificationId,

            @Schema(description = "안내 제목", example = "건강검진 사후관리 안내")
            String title,

            @Schema(description = "마지막 발송 결과(SENT, FAILED). 발송 시도가 없으면 null", example = "SENT", nullable = true)
            String deliveryStatus,

            @Schema(description = "처음 발송에 성공한 시각(UTC). 성공한 적이 없으면 null", example = "2026-12-17T05:30:00Z",
                    nullable = true)
            Instant sentAt,

            @Schema(description = "임직원이 연 시각(UTC). 아직이면 null", example = "2026-12-18T01:00:00Z", nullable = true)
            Instant readAt) {
    }

    /** 추가검진 한 차수. */
    public record AdditionalExam(
            @Schema(description = "추가검진 건 ID", example = "302")
            Long assignmentId,

            @Schema(description = "회차", example = "1")
            Integer roundNo,

            @Schema(description = "결과지 제출 기한", example = "2027-01-18", nullable = true)
            LocalDate dueOn,

            @Schema(description = "가장 최근 제출한 결과지 ID. 미제출이면 null", example = "502", nullable = true)
            Long submissionId,

            @Schema(description = "결과지 상태. 미제출이면 null", example = "PENDING_REVIEW", nullable = true)
            ReviewStatus reviewStatus) {
    }

    /** 상담 일정. */
    public record Consultation(
            @Schema(description = "상담 ID", example = "1")
            Long consultationId,

            @Schema(description = "상담 일시(UTC)", example = "2026-12-24T05:00:00Z")
            Instant scheduledAt,

            @Schema(description = "상담 장소", example = "보건실")
            String location,

            @Schema(description = "상담 완료 시각(UTC)", example = "2026-12-24T05:30:00Z", nullable = true)
            Instant completedAt,

            @Schema(description = "상담 취소 시각(UTC)", example = "2026-12-23T05:00:00Z", nullable = true)
            Instant canceledAt,

            @Schema(description = "상담 완료 메모. 완료 전이면 null", example = "확진검사 예약을 안내함", nullable = true)
            String memo) {
    }

    /** 임직원 체크리스트 항목. */
    public record ChecklistItem(
            @Schema(description = "항목 ID", example = "1")
            Long itemId,

            @Schema(description = "순서", example = "1")
            Integer sortOrder,

            @Schema(description = "항목 내용", example = "병원 예약하기")
            String itemText,

            @Schema(description = "임직원이 완료한 시각(UTC). 아직이면 null", example = "2026-12-19T05:00:00Z", nullable = true)
            Instant completedAt) {
    }
}
