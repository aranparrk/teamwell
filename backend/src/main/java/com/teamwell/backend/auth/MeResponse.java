package com.teamwell.backend.auth;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.employee.Employee;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 정보 응답(API-AUTH-007). 비밀번호 해시·Google subject·토큰 해시·건강정보는 넣지 않는다.
 */
public record MeResponse(
        @Schema(description = "계정 ID", example = "101")
        Long accountId,

        @Schema(description = "로그인 이메일", example = "employee@example.com")
        String email,

        @Schema(description = "계정 역할", example = "EMPLOYEE")
        AccountRole role,

        @Schema(description = "소속 기업 ID. 운영자는 null", example = "15", nullable = true)
        Long companyId,

        @Schema(description = "명부(임직원) ID. 운영자는 null", example = "201", nullable = true)
        Long employeeId,

        @Schema(description = "명부 이름. 운영자는 null", example = "홍길동", nullable = true)
        String name,

        @Schema(description = "소속 기업 이름. 운영자는 null", example = "가상기업", nullable = true)
        String companyName,

        @Schema(description = "명부 휴대전화. 운영자는 null. 변경은 인사 담당자에게 요청한다", example = "01012345678", nullable = true)
        String phoneNumber,

        @Schema(description = "Google 계정 연결 여부", example = "false")
        boolean googleLinked,

        @Schema(description = "일반 비밀번호 설정 여부. false면 Google 전용 계정이라 비밀번호 변경 메뉴를 숨긴다", example = "true")
        boolean passwordConfigured,

        @Schema(description = "이메일 인증 여부", example = "false")
        boolean emailVerified) {

    /** 계정과 현재 명부로 응답을 만든다. 운영자처럼 명부가 없으면 소속 관련 값은 null이다. */
    public static MeResponse of(Account account) {
        Employee employee = account.getEmployee();
        return new MeResponse(
                account.getId(),
                account.getEmail(),
                account.getRole(),
                employee != null ? employee.getCompany().getId() : null,
                employee != null ? employee.getId() : null,
                employee != null ? employee.getName() : null,
                employee != null ? employee.getCompany().getName() : null,
                employee != null ? employee.getPhoneNumber() : null,
                account.getGoogleSubject() != null,
                account.getPasswordHash() != null,
                account.getEmailVerifiedAt() != null);
    }
}
