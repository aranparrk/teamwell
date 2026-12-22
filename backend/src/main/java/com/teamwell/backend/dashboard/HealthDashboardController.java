package com.teamwell.backend.dashboard;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 대시보드 API(API-HEALTH-005). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "보건관리 대시보드 API", description = "보건관리 대시보드 조회")
@Validated
@RestController
@RequestMapping("/api/v1/dashboards/health")
public class HealthDashboardController {

    private final HealthDashboardService dashboardService;

    public HealthDashboardController(HealthDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "보건관리 대시보드 조회",
            description = "검진 연도의 검수·사후관리 숫자와 최근 발송한 안내를 조회합니다. 퇴사한 직원은 숫자에서 뺍니다.")
    @GetMapping
    public DataResponse<HealthDashboardResponse> getDashboard(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도. 없으면 올해", example = "2026")
            @RequestParam(required = false) Integer examYear
    ) {
        return DataResponse.of(dashboardService.get(principal, examYear));
    }
}
