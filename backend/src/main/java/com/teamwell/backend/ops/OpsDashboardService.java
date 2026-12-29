package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import com.teamwell.backend.ops.OpsCompanyReader.ListFilter;
import com.teamwell.backend.ops.dto.DashboardMetricsResponse;
import com.teamwell.backend.ops.dto.RecentCompanyResponse;
import com.teamwell.backend.ops.dto.UsageTrendResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영 대시보드 조회(API-OPS-001~003). 기업 숫자는 기업 목록(API-OPS-007)과 같은 조건으로 세어 서로 어긋나지 않게 한다.
 */
@Service
@RequiredArgsConstructor
public class OpsDashboardService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int TREND_MONTHS = 6;
    private static final int RECENT_COMPANY_COUNT = 5;

    private final OpsCompanyReader companyReader;
    private final OpsUsageReader usageReader;

    /** 등록 기업, 가입 대기, 초대 조치 필요 기업 수. 기업이 없으면 모두 0이다. */
    @Transactional(readOnly = true)
    public DashboardMetricsResponse getMetrics() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return new DashboardMetricsResponse(
                companyReader.count(filter(CompanyStatusFilter.ALL, now)),
                companyReader.count(filter(CompanyStatusFilter.PENDING, now)),
                companyReader.count(filter(CompanyStatusFilter.INVITE_REQUIRED, now)));
    }

    /** 이번 달을 포함한 최근 6개월의 누적 가입자 수. 오래된 달이 먼저 온다. 달은 한국 시간으로 나눈다. */
    @Transactional(readOnly = true)
    public List<UsageTrendResponse> getUsageTrends() {
        ZonedDateTime now = ZonedDateTime.now(SEOUL);
        YearMonth thisMonth = YearMonth.from(now);

        List<UsageTrendResponse> trends = new ArrayList<>();
        for (int monthsAgo = TREND_MONTHS - 1; monthsAgo > 0; monthsAgo--) {
            YearMonth month = thisMonth.minusMonths(monthsAgo);
            ZonedDateTime nextMonthStart = month.plusMonths(1).atDay(1).atStartOfDay(SEOUL);
            trends.add(new UsageTrendResponse(month.toString(), usageReader.countAtMonthEnd(toUtc(nextMonthStart))));
        }
        trends.add(new UsageTrendResponse(thisMonth.toString(), usageReader.countCurrent(toUtc(now))));
        return trends;
    }

    /** 최근에 등록한 기업 최대 5개. */
    @Transactional(readOnly = true)
    public List<RecentCompanyResponse> getRecentCompanies() {
        ListFilter all = filter(CompanyStatusFilter.ALL, LocalDateTime.now(ZoneOffset.UTC));
        return companyReader.findPage(all, 0, RECENT_COMPANY_COUNT).stream()
                .map(company -> new RecentCompanyResponse(company.companyId(), company.companyName(),
                        company.createdAt(), company.invitationStatus(), company.signupStatus()))
                .toList();
    }

    private static ListFilter filter(CompanyStatusFilter status, LocalDateTime now) {
        return new ListFilter(null, null, status, InviteStatusFilter.ALL, now);
    }

    private static LocalDateTime toUtc(ZonedDateTime value) {
        return value.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
