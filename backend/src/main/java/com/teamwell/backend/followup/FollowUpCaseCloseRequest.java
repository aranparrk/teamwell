package com.teamwell.backend.followup;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 사후관리 관리 완료·지정 취소 요청(API-HEALTH-010).
 */
public record FollowUpCaseCloseRequest(
        @Schema(description = "바꿀 상태. COMPLETED(관리 완료) 또는 CANCELED(지정 취소)", example = "COMPLETED")
        @NotBlank(message = "바꿀 상태를 선택해 주세요.")
        @Pattern(regexp = "COMPLETED|CANCELED", message = "상태는 관리 완료 또는 지정 취소만 선택할 수 있습니다.")
        String status,

        // follow_up_cases.closure_note는 TEXT지만 명세가 500자로 정했다(API-HEALTH-010).
        @Schema(description = "확인한 내용 메모(최대 500자). 비워도 된다", example = "확진검사 결과 확인함", nullable = true)
        @Size(max = 500, message = "메모는 500자 이내로 입력해 주세요.")
        String closureNote) {

    /** 요청한 상태. 검증을 통과한 값만 들어오므로 COMPLETED 또는 CANCELED다. */
    public FollowUpStatus targetStatus() {
        return FollowUpStatus.valueOf(status);
    }
}
