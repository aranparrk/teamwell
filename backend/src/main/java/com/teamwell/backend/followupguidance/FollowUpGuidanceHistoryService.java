package com.teamwell.backend.followupguidance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import com.teamwell.backend.accesslog.AccessType;
import com.teamwell.backend.accesslog.HealthDataAccessLogService;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.SelfHandlingPolicy;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.notification.DeliveryStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보건 담당자의 안내 발송 이력 조회(API-HEALTH-017, 018). 어느 기업의 자료를 볼지는 로그인한 계정으로 정한다(BE-23).
 * 조회만 하고 알림의 read_at(직원이 처음 연 시각)은 절대 바꾸지 않는다. 확인 완료는 직원이 열었을 때만 생긴다.
 */
@Service
public class FollowUpGuidanceHistoryService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int DEFAULT_PERIOD_DAYS = 30;
    private static final int UNREAD_OVER_DAYS = 7;

    /** 목록 조건. from·to는 한국 날짜이고 둘 다 포함한다. 비우면 오늘까지 최근 30일이다. */
    public record ListCondition(LocalDate from, LocalDate to, GuidanceReadStatus readStatus, Boolean unreadOver7Days,
            DeliveryStatus deliveryStatus, String keyword, int page, int size) {
    }

    private final ExamSubmissionService examSubmissionService;
    private final FollowUpGuidanceReader reader;
    private final HealthDataAccessLogService accessLogService;
    private final SelfHandlingPolicy selfHandlingPolicy;

    public FollowUpGuidanceHistoryService(ExamSubmissionService examSubmissionService, FollowUpGuidanceReader reader,
            HealthDataAccessLogService accessLogService,
            SelfHandlingPolicy selfHandlingPolicy) {
        this.examSubmissionService = examSubmissionService;
        this.reader = reader;
        this.accessLogService = accessLogService;
        this.selfHandlingPolicy = selfHandlingPolicy;
    }

    /**
     * 기간 안의 안내 목록과 건수. 열람 기록은 남기지 않는다(목록은 기록 대상이 아니다).
     * 기간은 알림을 만든 한국 날짜 기준이다. 건수와 확인율은 발송에 성공한 건만 세고, 실패한 건은 목록에만 나온다.
     */
    @Transactional(readOnly = true)
    public FollowUpGuidancePageResponse list(AuthenticatedAccount principal, ListCondition condition) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        LocalDate to = condition.to() != null ? condition.to() : LocalDate.now(SEOUL);
        LocalDate from = condition.from() != null ? condition.from() : to.minusDays(DEFAULT_PERIOD_DAYS - 1);
        if (from.isAfter(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "시작일은 종료일보다 늦을 수 없습니다.");
        }
        String keyword = condition.keyword() == null || condition.keyword().isBlank()
                ? null : condition.keyword().strip();
        FollowUpGuidanceReader.ListFilter filter = new FollowUpGuidanceReader.ListFilter(
                startOfDayUtc(from), startOfDayUtc(to.plusDays(1)), condition.readStatus(),
                Boolean.TRUE.equals(condition.unreadOver7Days()),
                LocalDateTime.now(ZoneOffset.UTC).minusDays(UNREAD_OVER_DAYS), condition.deliveryStatus(), keyword);

        long[] sentAndRead = reader.countSentAndRead(viewer.companyId(), filter);
        long sent = sentAndRead[0];
        long read = sentAndRead[1];
        Double readRate = sent == 0 ? null : Math.round((double) read / sent * 10000) / 10000.0;

        long totalCount = reader.countItems(viewer.companyId(), filter);
        List<FollowUpGuidanceListItemResponse> items = totalCount == 0 ? List.of()
                : reader.findItems(viewer.companyId(), filter, condition.page(), condition.size());
        int totalPages = (int) ((totalCount + condition.size() - 1) / condition.size());
        return new FollowUpGuidancePageResponse(new FollowUpGuidancePageResponse.Counts(sent, read, sent - read,
                readRate), items, condition.page(), condition.size(), totalCount, totalPages);
    }

    /**
     * 안내 한 건의 상세. 내용을 주기 전에 열람 기록(상세)을 남기고, 기록이 실패하면 내용도 돌려주지 않는다.
     * 기록의 대상 결과지는 이 사후관리의 근거 결과지다.
     */
    @Transactional
    public FollowUpGuidanceDetailResponse getDetail(AuthenticatedAccount principal, Long notificationId,
            String sourceIp) {
        ExamSubmissionService.Viewer viewer = examSubmissionService.viewer(principal);
        FollowUpGuidanceReader.DetailRow row = reader.findDetail(viewer.companyId(), notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));

        accessLogService.record(viewer.companyId(), viewer.accountId(), row.employeeId(), row.examSubmissionId(),
                sourceIp, AccessType.VIEW_RESULT);

        return new FollowUpGuidanceDetailResponse(row.notificationId(), row.caseId(), row.caseStatus(),
                row.employeeName(), row.title(), row.body(), row.createdByName(),
                reader.findDeliveries(notificationId), row.readAt(), row.employeeId().equals(viewer.employeeId()),
                selfHandlingPolicy.isBlocked(viewer, row.employeeId()), row.selfHandled(), row.draftId());
    }

    private LocalDateTime startOfDayUtc(LocalDate date) {
        return date.atStartOfDay(SEOUL).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}
