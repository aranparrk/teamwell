package com.teamwell.backend.followup;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.examsubmission.JudgmentCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 사후관리 대상 API(API-HEALTH-007~010). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "사후관리 대상 API", description = "사후관리 대상 지정, 사후관리 대상 목록 조회, 사후관리 대상 상세 조회, 사후관리 관리 완료·지정 취소")
@Validated
@RestController
@RequestMapping("/api/v1/follow-up-cases")
public class FollowUpCaseController {

    private final FollowUpCaseService followUpCaseService;

    public FollowUpCaseController(FollowUpCaseService followUpCaseService) {
        this.followUpCaseService = followUpCaseService;
    }

    @Operation(summary = "사후관리 대상 지정",
            description = "승인된 최신 정기검진 결과지를 근거로 안내 전 상태의 사후관리 건을 만듭니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 결과지이거나 다른 기업·퇴사 직원의 결과지 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409",
            description = "이미 대상으로 지정된 검진 건 (DUPLICATE_RESOURCE), 정기검진·최신·승인된 결과지가 아님 (INVALID_STATE)")
    @PostMapping
    public ResponseEntity<DataResponse<FollowUpCaseCreateResponse>> createFollowUpCase(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody FollowUpCaseCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(followUpCaseService.create(principal, request)));
    }

    @Operation(summary = "사후관리 대상 목록 조회",
            description = "같은 기업 재직 직원의 사후관리 건을 질환의심 먼저, 지정 시각 최신순으로 상태별 건수와 함께 조회합니다.")
    @GetMapping
    public DataResponse<FollowUpCasePageResponse> getFollowUpCases(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "사후관리 상태. 없으면 취소를 뺀 전체", example = "IN_PROGRESS")
            @RequestParam(required = false) FollowUpStatus status,
            @Parameter(description = "판정 코드. 없으면 전체", example = "GENERAL_DISEASE_SUSPECTED")
            @RequestParam(required = false) JudgmentCode judgment,
            @Parameter(description = "근거 검진 연도. 없으면 올해", example = "2026")
            @RequestParam(required = false) Integer examYear,
            @Parameter(description = "이름 또는 사번", example = "홍길동")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        var condition = new FollowUpCaseService.ListCondition(status, judgment, examYear, keyword, page, size);
        return DataResponse.of(followUpCaseService.list(principal, condition));
    }

    @Operation(summary = "사후관리 대상 상세 조회",
            description = "사후관리 건의 판정, 검사 항목, 안내 이력, 추가검진, 상담, 체크리스트를 조회하고 열람 기록을 남깁니다.")
    @ApiResponse(responseCode = "404", description = "없는 사후관리 건이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{caseId}")
    public DataResponse<FollowUpCaseDetailResponse> getFollowUpCase(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId,
            HttpServletRequest request
    ) {
        return DataResponse.of(followUpCaseService.getDetail(principal, caseId, request.getRemoteAddr()));
    }

    @Operation(summary = "사후관리 관리 완료·지정 취소",
            description = "관리 중인 건은 관리 완료로 닫고, 안내 전인 건은 지정을 취소합니다. 되돌릴 수 없습니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 사후관리 건이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409",
            description = "관리 중이 아닌데 완료, 안내 전이 아닌데 취소, 이미 닫힌 건 (INVALID_STATE)")
    @PatchMapping("/{caseId}")
    public DataResponse<FollowUpCaseCloseResponse> closeFollowUpCase(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId,
            @Valid @RequestBody FollowUpCaseCloseRequest request
    ) {
        return DataResponse.of(followUpCaseService.close(principal, caseId, request));
    }
}
