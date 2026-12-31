package com.teamwell.backend.followupconsultation;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 상담 일정 등록 요청(API-HEALTH-020).
 * 시각은 시간대가 붙은 값만 받는다(Z 또는 +09:00). 시간대가 있어야 한국 시간으로 지난 시각인지 정확히 가릴 수 있다.
 */
public record ConsultationCreateRequest(
        @Schema(description = "상담 일시(시간대 포함 ISO 8601). 지금보다 뒤여야 한다", example = "2027-01-05T14:00:00+09:00")
        @NotNull(message = "상담 날짜와 시간을 입력해 주세요.")
        @Future(message = "지난 시각에는 상담을 등록할 수 없습니다.")
        Instant scheduledAt,

        @Schema(description = "상담 장소(최대 200자)", example = "본관 건강관리실")
        @NotBlank(message = "상담 장소를 입력해 주세요.")
        @Size(max = 200, message = "장소는 200자 이내로 입력해 주세요.")
        String location) {
}
