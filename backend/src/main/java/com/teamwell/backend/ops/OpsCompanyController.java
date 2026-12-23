package com.teamwell.backend.ops;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;
import com.teamwell.backend.ops.dto.CompanyValidationResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Tag(name = "기업 API", description = "기업 등록 사전 검증, 기업 등록")
@Validated
@RestController
@RequestMapping("/api/v1/ops/companies")
@RequiredArgsConstructor
public class OpsCompanyController {

    private final OpsCompanyService opsCompanyService;

    // API-OPS-005: 기업 등록 사전 검증
    @Operation(
            summary = "기업 등록 사전 검증",
            description = "기업 및 최초 담당자 정보를 입력받아 사업자등록번호의 중복 여부를 확인합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "기업 등록 사전 검증 성공"),
            @ApiResponse(responseCode = "400", description = "입력값 오류 (VALIDATION_FAILED)"),
            @ApiResponse(responseCode = "409", description = "이미 등록된 사업자등록번호 (DUPLICATE_RESOURCE)")
    })
    @PostMapping("/validation")
    public ResponseEntity<DataResponse<CompanyValidationResponse>> validateCompany(
            @Valid @RequestBody CompanyValidationRequest request
    ) {
        CompanyValidationResponse response =
                opsCompanyService.validateCompany(request);

        return ResponseEntity.ok(DataResponse.of(response));
    }

    // API-OPS-006: 기업 등록
    @Operation(
            summary = "기업 등록",
            description = "기업과 최초 담당자 임시 명부를 저장하고 가입 초대 메일을 발송합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "기업 등록 결과 반환"),
            @ApiResponse(responseCode = "400", description = "입력값 오류 (VALIDATION_FAILED)"),
            @ApiResponse(responseCode = "409", description = "이미 등록된 사업자등록번호 (DUPLICATE_RESOURCE)")
    })
    @PostMapping
    public ResponseEntity<DataResponse<CompanyRegistrationResponse>> registerCompany(
            @AuthenticationPrincipal AuthenticatedAccount account,
            @Valid @RequestBody CompanyValidationRequest request
    ) {
        CompanyRegistrationResponse response =
                opsCompanyService.saveCompanyAndFirstAdmin(request, account);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(DataResponse.of(response));
    }
}
