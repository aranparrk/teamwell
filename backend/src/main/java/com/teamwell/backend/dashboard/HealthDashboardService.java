package com.teamwell.backend.dashboard;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.ReviewStatus;
import com.teamwell.backend.followup.ExamResultStatusLoader;
import com.teamwell.backend.followup.ExamResultStatusLoader.LatestResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건관리 대시보드 숫자(API-HEALTH-005). 조회만 하고 열람 기록은 남기지 않는다.
 * 어느 기업의 숫자를 셀지는 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class HealthDashboardService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int RECENT_GUIDANCE_COUNT = 5;
    /** 안내를 처음 보낸 뒤 이 기간이 지나도 열지 않으면 "미열람"으로 센다. */
    private static final Duration UNREAD_LIMIT = Duration.ofDays(7);

    private final ExamSubmissionService examSubmissionService;
    private final ExamResultStatusLoader statusLoader;
    private final HealthDashboardRepository repository;

    public HealthDashboardService(ExamSubmissionService examSubmissionService, ExamResultStatusLoader statusLoader,
            HealthDashboardRepository repository) {
        this.examSubmissionService = examSubmissionService;
        this.statusLoader = statusLoader;
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public HealthDashboardResponse get(AuthenticatedAccount principal, Integer examYear) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        short year = (short) (examYear != null ? examYear : LocalDate.now(SEOUL).getYear());
        long companyId = viewer.companyId();

        // 검수 대기·추출 확인 필요는 검진 결과 목록(API-HEALTH-001)과 같은 기준으로 센다.
        List<LatestResult> latest = statusLoader.loadLatest(companyId, year);
        long pendingReview = latest.stream().filter(r -> r.reviewStatus() == ReviewStatus.PENDING_REVIEW).count();
        long needsCheck = latest.stream()
                .filter(r -> examSubmissionService.needsCheck(r.submission(), r.judgments(), r.reviewStatus())).count();

        long pending = repository.countCasesByStatus(companyId, year, "PENDING");
        long inProgress = repository.countCasesByStatus(companyId, year, "IN_PROGRESS");
        long completed = repository.countCasesByStatus(companyId, year, "COMPLETED");
        long total = pending + inProgress + completed;
        Double completionRate = total == 0 ? null : Math.round((double) completed / total * 10000) / 10000.0;

        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).minus(UNREAD_LIMIT);
        List<HealthDashboardResponse.RecentGuidance> recent = repository
                .findRecentGuidances(companyId, year, RECENT_GUIDANCE_COUNT).stream()
                .map(g -> new HealthDashboardResponse.RecentGuidance(g.notificationId(), g.employeeName(),
                        g.title(), g.sentAt(), g.readAt()))
                .toList();

        return new HealthDashboardResponse(
                repository.countRegularAssignments(companyId, year),
                repository.countRegularNotSubmitted(companyId, year),
                pendingReview, needsCheck,
                new HealthDashboardResponse.FollowUp(pending, inProgress, completed),
                completionRate,
                repository.countUnsentDrafts(companyId, year),
                repository.countUnreadGuidancesSentBefore(companyId, year, cutoff),
                recent);
    }
}
