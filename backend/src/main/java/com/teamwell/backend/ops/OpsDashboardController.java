package com.teamwell.backend.ops;

import java.util.List;

import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.ops.dto.DashboardMetricsResponse;
import com.teamwell.backend.ops.dto.RecentCompanyResponse;
import com.teamwell.backend.ops.dto.UsageTrendResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "운영 대시보드 API", description = "운영 지표 조회, 월별 이용 추이 조회, 최근 등록 기업 조회")
@Validated
@RestController
@RequestMapping("/api/v1/ops/dashboard")
@RequiredArgsConstructor
public class OpsDashboardController {

    private final OpsDashboardService opsDashboardService;

    // API-OPS-001: 운영 대시보드 지표 조회
    @Operation(summary = "운영 지표 조회", description = "등록 기업, 담당자 가입 대기 기업, 초대 조치가 필요한 기업 수를 조회합니다.")
    @GetMapping("/metrics")
    public ResponseEntity<DataResponse<DashboardMetricsResponse>> getMetrics() {
        return ResponseEntity.ok(DataResponse.of(opsDashboardService.getMetrics()));
    }

    // API-OPS-002: 월별 이용 추이 조회
    @Operation(summary = "월별 이용 추이 조회",
            description = "최근 6개월의 월말(이번 달은 지금) 기준 누적 가입자 수를 조회합니다. 운영자와 비활성·소속 해제 계정은 뺍니다.")
    @GetMapping("/usage-trends")
    public ResponseEntity<DataResponse<List<UsageTrendResponse>>> getUsageTrends() {
        return ResponseEntity.ok(DataResponse.of(opsDashboardService.getUsageTrends()));
    }

    // API-OPS-003: 최근 등록 기업 조회
    @Operation(summary = "최근 등록 기업 조회", description = "최근에 등록한 기업을 최대 5개까지 조회합니다.")
    @GetMapping("/recent-companies")
    public ResponseEntity<DataResponse<List<RecentCompanyResponse>>> getRecentCompanies() {
        return ResponseEntity.ok(DataResponse.of(opsDashboardService.getRecentCompanies()));
    }
}
