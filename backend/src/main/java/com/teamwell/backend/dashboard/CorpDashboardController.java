package com.teamwell.backend.dashboard;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 기업 인사 담당자의 대시보드 API(API-CORP-001). */
@Tag(name = "기업 대시보드 API", description = "기업 인사 담당자 대시보드 조회")
@Validated
@RestController
@RequestMapping("/api/v1/dashboards/corp")
public class CorpDashboardController {

    private final CorpDashboardService dashboardService;

    public CorpDashboardController(CorpDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "기업 대시보드 조회", description = "선택한 검진 연도의 정기검진 현황, 마감 임박 미수검자와 최근 알림 발송 결과를 조회합니다.")
    @GetMapping
    public DataResponse<CorpDashboardResponse> getDashboard(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도. 비우면 올해", example = "2026")
            @RequestParam(required = false) Integer examYear) {
        return DataResponse.of(dashboardService.get(principal, examYear));
    }
}
