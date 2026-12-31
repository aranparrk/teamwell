package com.teamwell.backend.examreminder;

import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.NotificationType;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 검진 독려 대상과 발송 결과를 회사 범위로 조회한다. */
@Repository
public class CorpExamReminderRepository {

    record DeliveryAttempt(Long notificationId, DeliveryStatus deliveryStatus, Instant attemptedAt,
            String failureReason) {
    }

    private static final String HISTORY_FROM = """
            FROM notifications n
              JOIN exam_assignments a ON a.id = n.exam_assignment_id
              JOIN employees e ON e.id = a.employee_id
              JOIN notification_deliveries d ON d.id = (
                  SELECT d2.id FROM notification_deliveries d2
                  WHERE d2.notification_id = n.id
                  ORDER BY d2.attempted_at DESC, d2.id DESC
                  LIMIT 1
              )
            WHERE e.company_id = :companyId
              AND n.notification_type = 'EXAM_REMINDER'
              AND a.exam_type = 'REGULAR' AND a.round_no = 1
            """;

    record HistoryFilter(Long employeeId, NotificationType notificationType, DeliveryStatus deliveryStatus,
            LocalDateTime startAt, LocalDateTime endExclusive) {
    }

    private final JdbcClient jdbc;

    public CorpExamReminderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Long> findEligibleAssignmentIds(long companyId, short examYear, List<Long> assignmentIds) {
        return jdbc.sql("""
                SELECT a.id
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE a.id IN (:assignmentIds)
                  AND e.company_id = :companyId AND e.ended_at IS NULL
                  AND a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.attendance_status = 'NOT_EXAMINED'
                """)
                .param("assignmentIds", assignmentIds)
                .param("companyId", companyId)
                .param("examYear", examYear)
                .query(Long.class)
                .list();
    }

    public List<Long> findAllEligibleAssignmentIds(long companyId, short examYear) {
        return jdbc.sql("""
                SELECT a.id
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL
                  AND a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.attendance_status = 'NOT_EXAMINED'
                ORDER BY a.id
                """)
                .param("companyId", companyId)
                .param("examYear", examYear)
                .query(Long.class)
                .list();
    }

    public boolean lockRetryableNotification(long companyId, long notificationId) {
        return jdbc.sql("""
                SELECT n.id
                FROM notifications n
                  JOIN exam_assignments a ON a.id = n.exam_assignment_id
                  JOIN employees e ON e.id = a.employee_id
                WHERE n.id = :notificationId AND n.notification_type = 'EXAM_REMINDER'
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.attendance_status = 'NOT_EXAMINED'
                  AND e.company_id = :companyId AND e.ended_at IS NULL
                FOR UPDATE
                """)
                .param("notificationId", notificationId)
                .param("companyId", companyId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    public Optional<DeliveryStatus> findLatestDeliveryStatusForUpdate(long notificationId) {
        return jdbc.sql("""
                SELECT delivery_status
                FROM notification_deliveries
                WHERE notification_id = :notificationId
                ORDER BY attempted_at DESC, id DESC
                LIMIT 1
                FOR UPDATE
                """)
                .param("notificationId", notificationId)
                .query((rs, rowNum) -> DeliveryStatus.valueOf(rs.getString("delivery_status")))
                .optional();
    }

    public Optional<DeliveryAttempt> findLatestDeliveryAttempt(long notificationId) {
        return jdbc.sql("""
                SELECT notification_id, delivery_status, attempted_at, failure_reason
                FROM notification_deliveries
                WHERE notification_id = :notificationId
                ORDER BY attempted_at DESC, id DESC
                LIMIT 1
                """)
                .param("notificationId", notificationId)
                .query((rs, rowNum) -> new DeliveryAttempt(
                        rs.getLong("notification_id"),
                        DeliveryStatus.valueOf(rs.getString("delivery_status")),
                        UtcTimes.toInstant(rs.getObject("attempted_at", LocalDateTime.class)),
                        rs.getString("failure_reason")))
                .optional();
    }

    public long countHistory(long companyId, HistoryFilter filter) {
        return filteredQuery("SELECT COUNT(*)\n", companyId, filter)
                .query(Long.class)
                .single();
    }

    public List<CorpExamReminderPageResponse.Item> findHistory(long companyId, HistoryFilter filter,
            int page, int size) {
        return filteredQuery("""
                SELECT n.id AS notification_id, a.id AS assignment_id, e.id AS employee_id,
                       e.employee_no, e.name AS employee_name, n.notification_type, n.title,
                       d.delivery_status, d.failure_reason, n.read_at,
                       n.created_by_account_id IS NULL AS automatic, d.attempted_at AS sent_at
                """, companyId, filter)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, rowNum) -> new CorpExamReminderPageResponse.Item(
                        rs.getLong("notification_id"), rs.getLong("assignment_id"), rs.getLong("employee_id"),
                        rs.getString("employee_no"), rs.getString("employee_name"),
                        NotificationType.valueOf(rs.getString("notification_type")), rs.getString("title"),
                        DeliveryStatus.valueOf(rs.getString("delivery_status")), rs.getString("failure_reason"),
                        UtcTimes.toInstant(rs.getObject("read_at", LocalDateTime.class)),
                        rs.getBoolean("automatic"),
                        UtcTimes.toInstant(rs.getObject("sent_at", LocalDateTime.class))))
                .list();
    }

    private JdbcClient.StatementSpec filteredQuery(String select, long companyId, HistoryFilter filter) {
        StringBuilder sql = new StringBuilder(select).append(HISTORY_FROM);
        if (filter.employeeId() != null) {
            sql.append(" AND e.id = :employeeId");
        }
        if (filter.notificationType() != null) {
            sql.append(" AND n.notification_type = :notificationType");
        }
        if (filter.deliveryStatus() != null) {
            sql.append(" AND d.delivery_status = :deliveryStatus");
        }
        if (filter.startAt() != null) {
            sql.append(" AND d.attempted_at >= :startAt");
        }
        if (filter.endExclusive() != null) {
            sql.append(" AND d.attempted_at < :endExclusive");
        }
        if (select.startsWith("SELECT n.id")) {
            sql.append(" ORDER BY d.attempted_at DESC, d.id DESC LIMIT :limit OFFSET :offset");
        }
        var query = jdbc.sql(sql.toString()).param("companyId", companyId);
        if (filter.employeeId() != null) {
            query.param("employeeId", filter.employeeId());
        }
        if (filter.notificationType() != null) {
            query.param("notificationType", filter.notificationType().name());
        }
        if (filter.deliveryStatus() != null) {
            query.param("deliveryStatus", filter.deliveryStatus().name());
        }
        if (filter.startAt() != null) {
            query.param("startAt", filter.startAt());
        }
        if (filter.endExclusive() != null) {
            query.param("endExclusive", filter.endExclusive());
        }
        return query;
    }
}
