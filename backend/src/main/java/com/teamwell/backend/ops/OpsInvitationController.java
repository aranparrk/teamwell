package com.teamwell.backend.ops;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.ops.dto.InvitationSendResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "기업 초대 API", description = "가입 초대 메일 재발송")
@Validated
@RestController
@RequestMapping("/api/v1/ops/companies/{companyId}/invitation")
@RequiredArgsConstructor
public class OpsInvitationController {

    private final InvitationResendService invitationResendService;

    // API-OPS-004: 가입 초대 링크 발송 및 재발송
    @Operation(summary = "가입 초대 재발송", description = "기존 초대 링크를 무효화하고 새 링크를 메일로 보냅니다.")
    @ApiResponse(responseCode = "404", description = "없는 기업 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "이미 가입한 기업 (INVALID_STATE)")
    @ApiResponse(responseCode = "429", description = "재발송 대기 또는 차단 중 (RATE_LIMITED)")
    @ApiResponse(responseCode = "503", description = "메일 발송 실패 (SERVICE_UNAVAILABLE)")
    @PostMapping
    public ResponseEntity<DataResponse<InvitationSendResponse>> resend(
            @PathVariable Long companyId,
            @AuthenticationPrincipal AuthenticatedAccount account
    ) {
        return ResponseEntity.ok(DataResponse.of(invitationResendService.resend(companyId, account)));
    }
}
