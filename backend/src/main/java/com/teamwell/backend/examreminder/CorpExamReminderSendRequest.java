package com.teamwell.backend.examreminder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** 수동 검진 독려 발송 요청(API-CORP-018). */
public record CorpExamReminderSendRequest(

        @Schema(description = "독려할 정기검진 대상 ID 목록", example = "[501, 502]")
        @NotEmpty(message = "독려할 검진 대상을 선택해 주세요.")
        List<@NotNull(message = "검진 대상 ID를 입력해 주세요.") Long> assignmentIds) {
}
