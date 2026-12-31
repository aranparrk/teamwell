package com.teamwell.backend.account;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "계정 권한 API", description = "기업 임직원 계정의 권한 변경, 인사 담당자 권한 이관")
@Validated
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountRoleController {

    private final AccountRoleService accountRoleService;

    @Operation(summary = "임직원 권한 변경", description = "같은 기업 인사 담당자가 임직원의 계정 권한을 변경하고 기존 로그인을 만료합니다.")
    @ApiResponse(responseCode = "400", description = "운영자 권한은 이 API에서 지정할 수 없습니다.")
    @ApiResponse(responseCode = "404", description = "같은 기업의 계정이 아닙니다.")
    @ApiResponse(responseCode = "409", description = "마지막 인사 담당자 권한은 해제할 수 없습니다.")
    @PatchMapping("/{accountId}/role")
    public DataResponse<AccountRoleChangeResponse> changeRole(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long accountId,
            @Valid @RequestBody AccountRoleChangeRequest request) {
        return DataResponse.of(accountRoleService.changeRole(principal, accountId, request.role()));
    }

    @Operation(summary = "인사 담당자 권한 이관", description = "마지막 인사 담당자 권한을 같은 기업의 활성 임직원에게 넘기고 양쪽 로그인을 만료합니다.")
    @ApiResponse(responseCode = "400", description = "본인 계정 ID를 후임자로 지정했습니다 (VALIDATION_FAILED).")
    @ApiResponse(responseCode = "404", description = "같은 기업의 계정이 아닙니다.")
    @ApiResponse(responseCode = "409", description = "마지막 인사 담당자가 아니거나 후임자가 활성 일반 임직원이 아닙니다.")
    @PostMapping("/{accountId}/admin-transfer")
    public DataResponse<AccountAdminTransferResponse> transferCompanyAdmin(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long accountId) {
        return DataResponse.of(accountRoleService.transferCompanyAdmin(principal, accountId));
    }
}
