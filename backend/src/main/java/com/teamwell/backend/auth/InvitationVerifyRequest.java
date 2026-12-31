package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 최초 담당자 초대 링크 확인 요청(API-AUTH-008).
 */
public record InvitationVerifyRequest(
        @Schema(description = "초대 메일 링크의 token 값", example = "example-invitation-token")
        @NotBlank(message = "초대 링크를 다시 확인해 주세요.")
        @Size(max = 200, message = "초대 링크를 다시 확인해 주세요.")
        String invitationToken) {
}
