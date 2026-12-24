package com.teamwell.backend.followupconsultation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 상담 완료·취소 요청(API-HEALTH-021).
 */
public record ConsultationUpdateRequest(
        @Schema(description = "바꿀 상태. COMPLETED(상담 완료) 또는 CANCELED(취소)", example = "COMPLETED")
        @NotBlank(message = "바꿀 상태를 선택해 주세요.")
        @Pattern(regexp = "COMPLETED|CANCELED", message = "상태는 상담 완료 또는 취소만 선택할 수 있습니다.")
        String status,

        // 완료일 때만 필수라서 필수 검사는 서비스가 한다.
        @Schema(description = "완료 메모(최대 500자). 완료할 때 필수", example = "확진검사 예약을 안내함", nullable = true)
        @Size(max = 500, message = "메모는 500자 이내로 입력해 주세요.")
        String memo) {
}
