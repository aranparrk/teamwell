package com.teamwell.backend.followup;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 사후관리 후보 API(API-HEALTH-006). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "사후관리 후보 API", description = "사후관리 후보 목록 조회")
@Validated
@RestController
@RequestMapping("/api/v1/follow-up-candidates")
public class FollowUpCandidateController {

    private final FollowUpCandidateService candidateService;

    public FollowUpCandidateController(FollowUpCandidateService candidateService) {
        this.candidateService = candidateService;
    }

    @Operation(summary = "사후관리 후보 목록 조회",
            description = "승인된 최신 정기검진 결과지 중 사후관리가 필요한 판정이 있고 아직 대상이 아닌 직원을 질환의심 먼저 조회합니다.")
    @GetMapping
    public DataResponse<FollowUpCandidatePageResponse> getCandidates(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도. 없으면 올해", example = "2026")
            @RequestParam(required = false) Integer examYear,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        return DataResponse.of(candidateService.list(principal, examYear, page, size));
    }
}
