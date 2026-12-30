package com.teamwell.backend.examreminder;

import com.teamwell.backend.notification.NotificationType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** 수동 검진 독려 발송 요청(API-CORP-018). */
public record CorpExamReminderSendRequest(

        @Schema(description = "발송할 알림 종류. EXAM_REMINDER만 지원", example = "EXAM_REMINDER")
        @NotNull(message = "알림 종류를 입력해 주세요.")
        NotificationType notificationType,

        @Schema(description = "알림 본문. 비우면 기본 문구를 사용", example = "검진 마감일 전까지 검진을 완료해 주세요.")
        String message,

        @Schema(description = "독려할 정기검진 대상 ID 목록", example = "[501, 502]")
        List<@NotNull(message = "검진 대상 ID를 입력해 주세요.") Long> assignmentIds,

        @Schema(description = "true면 올해 미수검 재직자 전체에게 발송", example = "false")
        Boolean allNotExamined) {
}
