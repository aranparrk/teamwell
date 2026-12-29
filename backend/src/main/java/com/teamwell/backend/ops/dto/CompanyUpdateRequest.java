package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 기업 정보 부분 수정 요청(API-OPS-009). 보내지 않은 항목은 기존 값을 유지한다.
 * 비울 수 있는 항목이 없으므로 null도 보내지 않은 것으로 본다.
 */
public record CompanyUpdateRequest(

        @Schema(description = "기업명", example = "테스트 기업", nullable = true)
        @Size(max = 200, message = "기업명은 200자 이하로 입력해 주세요.")
        @Pattern(regexp = NOT_BLANK, message = "기업명을 입력해 주세요.")
        String companyName,

        @Schema(description = "사업자등록번호. 최초 담당자 가입 전에만 수정 가능", example = "0000000000",
                nullable = true)
        @Pattern(regexp = "(?:[0-9]{10}|[0-9]{3}-[0-9]{2}-[0-9]{5})",
                message = "사업자등록번호 10자리를 확인해 주세요.")
        String businessNumber,

        @Schema(description = "최초 담당자 이름. 가입 전에만 수정 가능", example = "테스트 담당자", nullable = true)
        @Size(max = 100, message = "담당자 이름은 100자 이하로 입력해 주세요.")
        @Pattern(regexp = NOT_BLANK, message = "최초 담당자 이름을 입력해 주세요.")
        String firstAdminName,

        @Schema(description = "최초 담당자 초대 이메일. 가입 전에만 수정 가능", example = "admin@example.com",
                nullable = true)
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        @Pattern(regexp = NOT_BLANK, message = "최초 담당자 이메일을 입력해 주세요.")
        String firstAdminEmail,

        @Schema(description = "최초 담당자 사번. 가입 전에만 수정 가능", example = "TEST001", nullable = true)
        @Size(max = 50, message = "사번은 50자 이하로 입력해 주세요.")
        @Pattern(regexp = NOT_BLANK, message = "최초 담당자 사번을 입력해 주세요.")
        String firstAdminEmployeeNo
) {

    private static final String NOT_BLANK = "(?s).*\\S.*";

    public CompanyUpdateRequest {
        // 등록할 때와 같이 입력 실수로 붙은 공백을 정리한다.
        companyName = companyName == null ? null : companyName.strip();
        firstAdminName = firstAdminName == null ? null : firstAdminName.strip();
        firstAdminEmployeeNo = firstAdminEmployeeNo == null ? null : firstAdminEmployeeNo.strip();
    }

    /** 최초 담당자 이름·이메일·사번 중 하나라도 보냈는지. */
    public boolean changesFirstAdmin() {
        return firstAdminName != null || firstAdminEmail != null || firstAdminEmployeeNo != null;
    }

    /** 수정할 항목을 하나도 보내지 않았는지. */
    public boolean hasNoChanges() {
        return companyName == null && businessNumber == null && !changesFirstAdmin();
    }
}
