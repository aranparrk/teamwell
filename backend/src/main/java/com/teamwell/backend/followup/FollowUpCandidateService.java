package com.teamwell.backend.followup;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.examsubmission.ExamType;
import com.teamwell.backend.examsubmission.ReviewStatus;
import com.teamwell.backend.followup.ExamResultStatusLoader.LatestResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사후관리 후보 조회(API-HEALTH-006). 어느 기업의 자료를 볼지는 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class FollowUpCandidateService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ExamSubmissionService examSubmissionService;
    private final ExamResultStatusLoader statusLoader;
    private final FollowUpCaseRepository caseRepository;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpCandidateService(ExamSubmissionService examSubmissionService,
            ExamResultStatusLoader statusLoader, FollowUpCaseRepository caseRepository,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.statusLoader = statusLoader;
        this.caseRepository = caseRepository;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 승인된 최신 정기검진 결과지 중 질환의심·유질환자 판정이 있고 아직 대상이 아닌 직원을 고른다.
     * 정기검진만 대상으로 하는 것은 명세에 없는 규칙이다(추가검진 결과지는 이미 대상인 정기검진 건에 딸려 있다).
     * 질환의심을 먼저, 그다음 승인 시각이 최근인 순으로 정렬한다. 상태가 계산 값이라 서버 메모리에서 거르고 나눈다.
     */
    @Transactional(readOnly = true)
    public FollowUpCandidatePageResponse list(AuthenticatedAccount principal,
            Integer examYear, int page, int size) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        short year = (short) (examYear != null ? examYear : LocalDate.now(SEOUL).getYear());

        // 다른 보건 담당자가 있으면 본인 결과지는 후보에서 뺀다.
        boolean hideOwn = selfHandlingPolicy.isBlocked(viewer, viewer.employeeId());

        List<LatestResult> eligible = statusLoader.loadLatest(viewer.companyId(), year).stream()
                .filter(r -> r.submission().getExamAssignment().getExamType() == ExamType.REGULAR)
                .filter(r -> r.reviewStatus() == ReviewStatus.APPROVED)
                .filter(r -> FollowUpJudgments.hasTarget(r.judgments()))
                .filter(r -> !hideOwn
                        || !r.submission().getExamAssignment().getEmployee().getId().equals(viewer.employeeId()))
                .toList();

        Set<Long> alreadyTargets = eligible.isEmpty() ? Set.of() : new HashSet<>(caseRepository
                .findActiveAssignmentIds(eligible.stream().map(r -> r.submission().getExamAssignment().getId()).toList()));

        Comparator<LatestResult> order = Comparator
                .comparing((LatestResult r) -> !FollowUpJudgments.hasSuspected(r.judgments()))   // 질환의심이 먼저
                .thenComparing(LatestResult::lastReviewedAt, Comparator.reverseOrder())
                .thenComparing(r -> r.submission().getId());
        List<FollowUpCandidateResponse> matched = eligible.stream()
                .filter(r -> !alreadyTargets.contains(r.submission().getExamAssignment().getId()))
                .sorted(order)
                .map(r -> {
                    var assignment = r.submission().getExamAssignment();
                    var employee = assignment.getEmployee();
                    return new FollowUpCandidateResponse(r.submission().getId(), assignment.getId(),
                            employee.getName(), employee.getEmployeeNo(), employee.getDepartment(), r.judgments(),
                            UtcTimes.toInstant(r.lastReviewedAt()),
                            employee.getId().equals(viewer.employeeId()));
                })
                .toList();

        int from = (int) Math.min((long) page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        return new FollowUpCandidatePageResponse(matched.subList(from, to), page, size, matched.size(),
                (matched.size() + size - 1) / size);
    }
}
