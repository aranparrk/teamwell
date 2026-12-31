package com.teamwell.backend.followupdraft;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 직접 작성 안내문 만들기 응답. 본문은 주지 않는다. 내용은 상세 조회에서 열람 기록과 함께 받는다.
 */
public record FollowUpManualDraftCreateResponse(
        @Schema(description = "초안 ID", example = "1002")
        Long draftId) {
}
