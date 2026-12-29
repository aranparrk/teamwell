package com.teamwell.backend.auth;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 최초 담당자 초대 링크 확인 응답(API-AUTH-008).
 * status가 VALID일 때만 나머지 칸을 채운다. 못 쓰는 링크로는 이름·기업명 같은 정보를 알려 주지 않는다.
 */
public record InvitationVerifyResponse(
        @Schema(description = "초대 링크 상태", example = "VALID")
        InvitationStatus status,

        @Schema(description = "초대 만료 시각", example = "2026-12-28T08:00:00Z")
        Instant expiresAt,

        @Schema(description = "가입 증표. 회원가입 요청에 그대로 보낸다", example = "example-signup-token")
        String signupToken,

        @Schema(description = "가입 유형", example = "FIRST_COMPANY_ADMIN")
        RegistrationType registrationType,

        @Schema(description = "운영자가 등록한 사번", example = "TEST-0001")
        String employeeNo,

        @Schema(description = "운영자가 등록한 이름", example = "홍길동")
        String name,

        @Schema(description = "기업명", example = "테스트기업(가짜)")
        String companyName,

        @Schema(description = "일부를 가린 초대 이메일", example = "h***@example.com")
        String invitedEmailMasked,

        @Schema(description = "가입할 때 직접 채워야 하는 명부 칸 이름", example = "[\"phoneNumber\", \"birthDate\"]")
        List<String> missingFields) {

    /** 못 쓰는 링크의 응답. 상태만 알려 주고 나머지는 비운다. */
    public static InvitationVerifyResponse unusable(InvitationStatus status) {
        return new InvitationVerifyResponse(status, null, null, null, null, null, null, null, null);
    }
}
