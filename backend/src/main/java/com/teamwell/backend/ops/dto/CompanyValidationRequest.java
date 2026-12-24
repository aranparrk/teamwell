package com.teamwell.backend.ops.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CompanyValidationRequest(

        @Schema(description = "기업명", example = "테스트 기업")
        @NotBlank(message = "기업명을 입력해 주세요.")
        @Size(max = 200, message = "기업명은 200자 이하로 입력해 주세요.")
        String companyName,

        @Schema(description = "사업자등록번호", example = "0000000000")
        @NotBlank(message = "사업자등록번호를 입력해 주세요.")
        @Pattern(regexp = "(?:[0-9]{10}|[0-9]{3}-[0-9]{2}-[0-9]{5})",
                message = "사업자등록번호 10자리를 확인해 주세요.")
        String businessNumber,

        @Schema(description = "최초 담당자 이름", example = "테스트 담당자")
        @NotBlank(message = "최초 담당자 이름을 입력해 주세요.")
        @Size(max = 100, message = "담당자 이름은 100자 이하로 입력해 주세요.")
        String firstAdminName,

        @Schema(description = "최초 담당자 초대 이메일", example = "admin@example.com")
        @NotBlank(message = "최초 담당자 이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String firstAdminEmail,

        @Schema(description = "최초 담당자 사번", example = "TEST001")
        @NotBlank(message = "최초 담당자 사번을 입력해 주세요.")
        @Size(max = 50, message = "사번은 50자 이하로 입력해 주세요.")
        String firstAdminEmployeeNo
) {
    public CompanyValidationRequest {
        // 명부에 입력 실수로 붙은 공백이 저장되지 않도록 이름과 사번을 정리한다.
        companyName = companyName == null ? null : companyName.strip();
        firstAdminName = firstAdminName == null ? null : firstAdminName.strip();
        firstAdminEmployeeNo = firstAdminEmployeeNo == null ? null : firstAdminEmployeeNo.strip();
    }
}
