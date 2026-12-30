package com.teamwell.backend.examreminder;

import io.swagger.v3.oas.annotations.media.Schema;

/** 수동 검진 독려 발송 결과(API-CORP-018). */
public record CorpExamReminderSendResponse(

        @Schema(description = "요청한 검진 대상 수", example = "5")
        int requestedCount,

        @Schema(description = "발송에 성공한 수", example = "4")
        int sentCount,

        @Schema(description = "대상 조건에 맞지 않거나 발송에 실패한 수", example = "1")
        int failedCount) {
}
