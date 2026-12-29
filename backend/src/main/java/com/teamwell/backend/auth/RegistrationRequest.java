package com.teamwell.backend.auth;

import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.employee.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 이메일·비밀번호 회원가입 요청(API-AUTH-013).
 */
public record RegistrationRequest(
        @Schema(description = "인증번호 확인이나 초대 링크 확인을 마치고 받은 가입 증표", example = "example-signup-token")
        @NotBlank(message = "본인 인증을 먼저 진행해 주세요.")
        String signupToken,

        @Schema(description = "로그인에 쓸 이메일", example = "employee@teamwell.test")
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식을 확인해 주세요.")
        @Size(max = 254, message = "이메일은 254자 이하로 입력해 주세요.")
        String email,

        // 공백도 비밀번호 글자로 본다. 최대 길이는 아주 긴 값으로 해시 계산을 오래 시키는 것을 막는다.
        @Schema(description = "비밀번호. 15자 이상 128자 이하", example = "fake-password-only-for-test")
        @NotNull(message = "비밀번호를 입력해 주세요.")
        @Size(min = 15, max = 128, message = "비밀번호는 15자 이상 128자 이하로 입력해 주세요.")
        String password,

        @Schema(description = "비밀번호 확인", example = "fake-password-only-for-test")
        @NotEmpty(message = "비밀번호를 한 번 더 입력해 주세요.")
        String passwordConfirmation,

        @Schema(description = "동의한 약관 목록")
        @NotEmpty(message = "필수 약관에 동의해 주세요.")
        List<@NotNull(message = "약관 동의 내용을 확인해 주세요.") @Valid TermConsent> consents,

        @Schema(description = "명부에서 비어 있던 정보. 최초 인사 담당자만 보내고 임직원은 보내지 않는다")
        @Valid
        SignupProfile profile) {

    public record TermConsent(
            @Schema(description = "약관 종류", example = "SERVICE_TERMS")
            @NotBlank(message = "약관 종류를 확인해 주세요.")
            String termCode,

            @Schema(description = "동의한 약관 버전", example = "v0.1")
            @NotBlank(message = "약관 버전을 확인해 주세요.")
            String termVersion) {
    }

    /** 최초 인사 담당자가 직접 채우는 명부 정보. 명부에 이미 있는 칸은 보내지 않아도 되므로 필수로 두지 않는다. */
    public record SignupProfile(
            @Schema(description = "휴대전화 번호", example = "010-0000-0001")
            @Pattern(regexp = "01[0-9]-?[0-9]{3,4}-?[0-9]{4}", message = "휴대전화 번호를 확인해 주세요.")
            String phoneNumber,

            @Schema(description = "생년월일", example = "1990-01-01")
            @Past(message = "생년월일을 확인해 주세요.")
            LocalDate birthDate,

            @Schema(description = "성별", example = "FEMALE")
            Gender gender,

            @Schema(description = "부서", example = "인사팀")
            @Size(max = 100, message = "부서는 100자 이하로 입력해 주세요.")
            String department,

            @Schema(description = "직급", example = "매니저")
            @Size(max = 100, message = "직급은 100자 이하로 입력해 주세요.")
            String jobTitle,

            @Schema(description = "사내메일. 로그인 이메일과 달라도 된다", example = "hr@teamwell.test")
            @Email(message = "사내메일 형식을 확인해 주세요.")
            @Size(max = 254, message = "사내메일은 254자 이하로 입력해 주세요.")
            String workEmail,

            @Schema(description = "입사일", example = "2020-01-01")
            LocalDate joinedOn) {
    }
}
