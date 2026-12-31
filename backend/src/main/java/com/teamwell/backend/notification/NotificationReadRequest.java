package com.teamwell.backend.notification;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 알림 읽음 처리 요청(API-COMMON-002). 읽지 않음으로 되돌리는 기능은 없어 true만 받는다.
 */
public record NotificationReadRequest(
        @Schema(description = "읽음 여부. true만 보낼 수 있다", example = "true")
        @NotNull(message = "읽음 여부를 보내 주세요.")
        @AssertTrue(message = "읽음 처리만 할 수 있습니다.")
        Boolean read) {
}
