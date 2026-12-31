package com.teamwell.backend.dashboard;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 내 건강 대시보드 API(API-EMP-001). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 본다.
 */
@Tag(name = "내 건강 대시보드 API", description = "내 건강 대시보드 조회")
@Validated
@RestController
@RequestMapping("/api/v1/dashboards/me")
public class MyDashboardController {

    private final MyDashboardService dashboardService;

    public MyDashboardController(MyDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "내 건강 대시보드 조회",
            description = "로그인한 임직원 본인의 올해 정기검진, 관리 중인 사후관리, 다음 상담, 읽지 않은 알림 수를 조회합니다.")
    @GetMapping
    public DataResponse<MyDashboardResponse> getMyDashboard(
            @AuthenticationPrincipal AuthenticatedAccount principal
    ) {
        return DataResponse.of(dashboardService.get(principal));
    }
}
