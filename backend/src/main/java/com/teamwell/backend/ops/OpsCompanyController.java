package com.teamwell.backend.ops;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.ops.dto.CompanyDetailResponse;
import com.teamwell.backend.ops.dto.CompanyPageResponse;
import com.teamwell.backend.ops.dto.CompanyRegistrationResponse;
import com.teamwell.backend.ops.dto.CompanyUpdateRequest;
import com.teamwell.backend.ops.dto.CompanyUpdateResponse;
import com.teamwell.backend.ops.dto.CompanyValidationRequest;
import com.teamwell.backend.ops.dto.CompanyValidationResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Tag(name = "기업 API", description = "기업 등록 사전 검증, 기업 등록, 기업 목록 조회, 기업 상세 조회, 기업 정보 수정")
@Validated
@RestController
@RequestMapping("/api/v1/ops/companies")
@RequiredArgsConstructor
public class OpsCompanyController {

    private final OpsCompanyService opsCompanyService;
    private final OpsCompanyListService opsCompanyListService;
    private final OpsCompanyDetailService opsCompanyDetailService;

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

    // API-OPS-007: 기업 목록 조회
    @Operation(
            summary = "기업 목록 조회",
            description = "기업명·기업코드·사업자등록번호 검색과 가입 상태 조건에 맞는 기업을 최근 등록순으로 조회합니다."
    )
    @GetMapping
    public ResponseEntity<DataResponse<CompanyPageResponse>> getCompanies(
            @Parameter(description = "기업명·기업코드·사업자등록번호. 사업자등록번호는 하이픈이 있어도 됩니다.",
                    example = "테스트")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "가입 상태(ALL: 전체, INVITE_REQUIRED: 초대 필요, PENDING: 가입 대기, "
                    + "COMPLETED: 가입 완료)", example = "ALL")
            @RequestParam(defaultValue = "ALL") CompanyStatusFilter status,
            @Parameter(description = "초대 상태(ALL: 전체, NOT_SENT: 미발송, FAILED: 발송 실패, EXPIRED: 링크 만료). "
                    + "status가 INVITE_REQUIRED일 때만 적용됩니다.", example = "ALL")
            @RequestParam(defaultValue = "ALL") InviteStatusFilter inviteStatus,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        return ResponseEntity.ok(DataResponse.of(
                opsCompanyListService.list(keyword, status, inviteStatus, page, size)));
    }

    // API-OPS-008: 기업 상세 조회
    @Operation(
            summary = "기업 상세 조회",
            description = "기업 정보와 최초 담당자 정보, 초대·가입 상태, 기업코드를 조회합니다."
    )
    @ApiResponse(responseCode = "404", description = "없는 기업 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{companyId}")
    public ResponseEntity<DataResponse<CompanyDetailResponse>> getCompany(@PathVariable Long companyId) {
        return ResponseEntity.ok(DataResponse.of(opsCompanyDetailService.getDetail(companyId)));
    }

    // API-OPS-009: 기업 정보 수정
    @Operation(
            summary = "기업 정보 수정",
            description = "보낸 항목만 수정합니다. 초대 이메일을 바꾸면 기존 링크를 취소하고 미발송 상태로 돌리며, 메일은 보내지 않습니다."
    )
    @ApiResponse(responseCode = "404", description = "없는 기업 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "가입 완료 후 사업자등록번호·최초 담당자 정보 수정 (INVALID_STATE), "
            + "다른 기업이 쓰는 사업자등록번호 (DUPLICATE_RESOURCE)")
    @PatchMapping("/{companyId}")
    public ResponseEntity<DataResponse<CompanyUpdateResponse>> updateCompany(
            @PathVariable Long companyId,
            @Valid @RequestBody CompanyUpdateRequest request,
            @AuthenticationPrincipal AuthenticatedAccount account
    ) {
        return ResponseEntity.ok(DataResponse.of(opsCompanyDetailService.update(companyId, request, account)));
    }
}
