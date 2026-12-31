package com.teamwell.backend.followupguidance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.NotificationType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 사후관리 안내 알림의 발송 이력을 읽는다(API-HEALTH-016~018). 모든 시각은 DB의 UTC 값이다.
 * 어느 기업의 자료인지는 항상 로그인한 계정의 기업(companyId)으로 거르고, 퇴사한 직원의 건은 뺀다.
 * 발송에 성공한 시각(sentAt)은 notification_deliveries에서 SENT인 가장 이른 시도다.
 */
@Component
public class FollowUpGuidanceReader {

    /** 다시 보내기 대상 알림. 사후관리 안내면 caseId, 검진 건에 딸린 알림이면 assignmentId가 있다. */
    public record RetryTarget(Long notificationId, NotificationType type, Long caseId, Long assignmentId,
            Long employeeId) {
    }

    /** 목록 조건. 기간은 UTC 시각으로 바꾼 반열린 구간 [fromUtc, toUtc)이다. */
    public record ListFilter(LocalDateTime fromUtc, LocalDateTime toUtc, GuidanceReadStatus readStatus,
            boolean unreadOver7Days, LocalDateTime unreadCutoffUtc, DeliveryStatus deliveryStatus, String keyword) {
    }

    /** 상세 한 건의 본체. 열람 기록을 남길 때 쓰는 직원·결과지 ID를 함께 담는다. */
    public record DetailRow(Long notificationId, Long caseId, FollowUpStatus caseStatus, Long employeeId,
            String employeeName, String title, String body, String createdByName, Instant readAt,
            Long examSubmissionId, boolean selfHandled, Long draftId) {
    }

    /**
     * "7일 넘게 안 읽음"에서 쓰는 조건. 같은 사후관리 건에서 마지막으로 성공한 안내만, 관리 중인 건만 센다.
     * 재안내하면 옛 안내는 빠진다. 마지막은 처음 성공한 시각으로 정하고, 같으면 알림 번호가 큰 쪽이다.
     * 바깥 쿼리에 n(notifications), c(follow_up_cases), s(알림별 첫 성공 시각 sent_at)가 있어야 한다.
     */
    public static final String LATEST_IN_PROGRESS_CONDITION = """
             AND c.status = 'IN_PROGRESS' AND NOT EXISTS (
                SELECT 1 FROM notifications later
                  JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                        FROM notification_deliveries WHERE delivery_status = 'SENT'
                        GROUP BY notification_id) ls ON ls.notification_id = later.id
                WHERE later.follow_up_case_id = n.follow_up_case_id
                  AND later.notification_type = 'FOLLOW_UP_GUIDANCE'
                  AND (ls.sent_at > s.sent_at OR (ls.sent_at = s.sent_at AND later.id > n.id)))
            """;

    private static final String FROM_AND_BASE_WHERE = """
            FROM notifications n
              JOIN follow_up_cases c ON c.id = n.follow_up_case_id
              JOIN employees e ON e.id = c.employee_id
              LEFT JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                         FROM notification_deliveries WHERE delivery_status = 'SENT'
                         GROUP BY notification_id) s ON s.notification_id = n.id
            WHERE n.notification_type = 'FOLLOW_UP_GUIDANCE'
              AND e.company_id = :companyId AND e.ended_at IS NULL
              AND n.created_at >= :fromUtc AND n.created_at < :toUtc
            """;

    private final JdbcClient jdbc;

    public FollowUpGuidanceReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 다시 보낼 수 있는 알림 한 건. 같은 기업의 재직 직원에게 보건 담당자가 만든 사후관리 안내·결과지 반려·추가검진 재안내만 찾는다.
     * 없거나 다른 기업·퇴사자·보건 담당자가 만들지 않은 알림은 비어 있다.
     */
    public Optional<RetryTarget> findRetryTarget(long companyId, long notificationId) {
        return jdbc.sql("""
                SELECT n.id, n.notification_type, n.follow_up_case_id, n.exam_assignment_id, e.id AS employee_id
                FROM notifications n
                  JOIN accounts creator ON creator.id = n.created_by_account_id AND creator.role = 'HEALTH_MANAGER'
                  LEFT JOIN follow_up_cases c ON c.id = n.follow_up_case_id
                  LEFT JOIN exam_assignments ea ON ea.id = n.exam_assignment_id
                  JOIN employees e ON e.id = COALESCE(c.employee_id, ea.employee_id)
                WHERE n.id = :notificationId
                  AND n.notification_type IN ('FOLLOW_UP_GUIDANCE', 'EXAM_REJECTED', 'EXAM_REMINDER')
                  AND e.company_id = :companyId AND e.ended_at IS NULL
                """)
                .param("notificationId", notificationId).param("companyId", companyId)
                .query((rs, rowNum) -> new RetryTarget(rs.getLong("id"),
                        NotificationType.valueOf(rs.getString("notification_type")),
                        rs.getObject("follow_up_case_id", Long.class), rs.getObject("exam_assignment_id", Long.class),
                        rs.getLong("employee_id")))
                .optional();
    }

    /** 알림 행을 잠근다(SELECT ... FOR UPDATE). 사후관리 건에 딸리지 않은 알림을 동시에 다시 보내지 못하게 한다. */
    public void lockNotification(long notificationId) {
        jdbc.sql("SELECT id FROM notifications WHERE id = :id FOR UPDATE").param("id", notificationId)
                .query(Long.class).optional();
    }

    /**
     * 이 알림에 성공한 발송 기록이 있는지. 잠금 읽기(FOR UPDATE)라서 같은 순간에 들어온 다른 요청이 방금 커밋한 성공 기록도 본다.
     * 일반 조회는 트랜잭션 시작 때의 모습을 보므로 이 확인에는 쓰지 않는다.
     */
    public boolean hasSentDeliveryForUpdate(long notificationId) {
        return jdbc.sql("""
                SELECT id FROM notification_deliveries
                WHERE notification_id = :id AND delivery_status = 'SENT' LIMIT 1 FOR UPDATE
                """)
                .param("id", notificationId).query(Long.class).optional().isPresent();
    }

    /** 기간 안의 발송 성공 건수와 그중 열람된 건수. 목록의 다른 조건은 반영하지 않는다. */
    public long[] countSentAndRead(long companyId, ListFilter filter) {
        return jdbc.sql("SELECT COUNT(s.sent_at) AS sent, "
                + "COUNT(CASE WHEN s.sent_at IS NOT NULL AND n.read_at IS NOT NULL THEN 1 END) AS read_count "
                + FROM_AND_BASE_WHERE)
                .param("companyId", companyId).param("fromUtc", filter.fromUtc()).param("toUtc", filter.toUtc())
                .query((rs, rowNum) -> new long[] {rs.getLong("sent"), rs.getLong("read_count")})
                .single();
    }

    public long countItems(long companyId, ListFilter filter) {
        Map<String, Object> params = new HashMap<>();
        String where = conditions(companyId, filter, params);
        return jdbc.sql("SELECT COUNT(*) " + FROM_AND_BASE_WHERE + where).params(params).query(Long.class).single();
    }

    public List<FollowUpGuidanceListItemResponse> findItems(long companyId, ListFilter filter, int page, int size) {
        Map<String, Object> params = new HashMap<>();
        String where = conditions(companyId, filter, params);
        params.put("limit", size);
        params.put("offset", (long) page * size);
        return jdbc.sql("""
                SELECT n.id, n.follow_up_case_id, c.status, e.name, n.title, n.read_at, s.sent_at, n.follow_up_draft_id
                """ + FROM_AND_BASE_WHERE + where + """
                ORDER BY n.created_at DESC, n.id DESC
                LIMIT :limit OFFSET :offset
                """)
                .params(params)
                .query((rs, rowNum) -> toItem(rs))
                .list();
    }

    /** 사후관리 안내 알림 한 건의 본체. 없거나 사후관리 안내가 아니거나 다른 기업·퇴사자면 비어 있다. */
    public Optional<DetailRow> findDetail(long companyId, long notificationId) {
        return jdbc.sql("""
                SELECT n.id, n.follow_up_case_id, n.follow_up_draft_id, c.status, c.exam_submission_id, e.id AS employee_id, e.name,
                       n.title, n.body, n.read_at, ce.name AS created_by_name,
                       COALESCE(ca.employee_id = e.id, FALSE) AS self_handled
                FROM notifications n
                  JOIN follow_up_cases c ON c.id = n.follow_up_case_id
                  JOIN employees e ON e.id = c.employee_id
                  LEFT JOIN accounts ca ON ca.id = n.created_by_account_id
                  LEFT JOIN employees ce ON ce.id = ca.employee_id
                WHERE n.id = :notificationId AND n.notification_type = 'FOLLOW_UP_GUIDANCE'
                  AND e.company_id = :companyId AND e.ended_at IS NULL
                """)
                .param("notificationId", notificationId).param("companyId", companyId)
                .query((rs, rowNum) -> new DetailRow(rs.getLong("id"), rs.getLong("follow_up_case_id"),
                        FollowUpStatus.valueOf(rs.getString("status")), rs.getLong("employee_id"),
                        rs.getString("name"), rs.getString("title"), rs.getString("body"),
                        rs.getString("created_by_name"), toInstant(rs, "read_at"),
                        rs.getLong("exam_submission_id"), rs.getBoolean("self_handled"),
                        rs.getObject("follow_up_draft_id", Long.class)))
                .optional();
    }

    /** 발송 시도를 오래된 순으로. */
    public List<FollowUpGuidanceDetailResponse.Delivery> findDeliveries(long notificationId) {
        return jdbc.sql("""
                SELECT delivery_status, failure_reason, attempted_at FROM notification_deliveries
                WHERE notification_id = :id ORDER BY attempted_at ASC, id ASC
                """)
                .param("id", notificationId)
                .query((rs, rowNum) -> new FollowUpGuidanceDetailResponse.Delivery(
                        DeliveryStatus.valueOf(rs.getString("delivery_status")), rs.getString("failure_reason"),
                        toInstant(rs, "attempted_at")))
                .list();
    }

    /** 목록 조건을 WHERE 뒤에 이어 붙일 문장으로 만들고 값은 params에 담는다. 사용자 입력은 문장에 직접 넣지 않는다. */
    private String conditions(long companyId, ListFilter filter, Map<String, Object> params) {
        params.put("companyId", companyId);
        params.put("fromUtc", filter.fromUtc());
        params.put("toUtc", filter.toUtc());
        StringBuilder sql = new StringBuilder();
        if (filter.readStatus() == GuidanceReadStatus.READ) {
            sql.append(" AND n.read_at IS NOT NULL\n");
        } else if (filter.readStatus() == GuidanceReadStatus.UNREAD) {
            // 열어 볼 수 있는 것은 발송에 성공한 안내뿐이라, 실패한 안내는 "안 읽음"에 넣지 않는다.
            sql.append(" AND s.sent_at IS NOT NULL AND n.read_at IS NULL\n");
        }
        if (filter.unreadOver7Days()) {
            sql.append(" AND s.sent_at IS NOT NULL AND n.read_at IS NULL AND s.sent_at <= :unreadCutoffUtc\n");
            sql.append(LATEST_IN_PROGRESS_CONDITION);
            params.put("unreadCutoffUtc", filter.unreadCutoffUtc());
        }
        if (filter.deliveryStatus() == DeliveryStatus.SENT) {
            sql.append(" AND s.sent_at IS NOT NULL\n");
        } else if (filter.deliveryStatus() == DeliveryStatus.FAILED) {
            sql.append(" AND s.sent_at IS NULL\n");
        }
        if (filter.keyword() != null) {
            sql.append(" AND (LOCATE(LOWER(:keyword), LOWER(e.name)) > 0 "
                    + "OR LOCATE(LOWER(:keyword), LOWER(e.employee_no)) > 0)\n");
            params.put("keyword", filter.keyword());
        }
        return sql.toString();
    }

    private FollowUpGuidanceListItemResponse toItem(ResultSet rs) throws SQLException {
        Instant sentAt = toInstant(rs, "sent_at");
        return new FollowUpGuidanceListItemResponse(rs.getLong("id"), rs.getLong("follow_up_case_id"),
                FollowUpStatus.valueOf(rs.getString("status")), rs.getString("name"), rs.getString("title"),
                sentAt == null ? DeliveryStatus.FAILED : DeliveryStatus.SENT, sentAt, toInstant(rs, "read_at"),
                rs.getObject("follow_up_draft_id", Long.class));
    }

    private Instant toInstant(ResultSet rs, String column) throws SQLException {
        return UtcTimes.toInstant(rs.getObject(column, LocalDateTime.class));
    }
}
