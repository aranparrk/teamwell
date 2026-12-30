package com.teamwell.backend.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.notification.DeliveryStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 기업 대시보드의 올해 정기검진과 알림 발송 기록을 읽는다. */
@Repository
public class CorpDashboardRepository {

    private static final int RECENT_NOTIFICATION_LIMIT = 5;

    record Counts(long assignmentCount, long completedCount, long notExaminedCount, long pendingConfirmationCount) {
    }

    private final JdbcClient jdbc;

    public CorpDashboardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Counts counts(long companyId, short examYear) {
        return jdbc.sql("""
                SELECT COUNT(CASE WHEN a.attendance_status <> 'EXCLUDED' THEN 1 END) AS assignment_count,
                       COUNT(CASE WHEN a.attendance_status = 'COMPLETED' THEN 1 END) AS completed_count,
                       COUNT(CASE WHEN a.attendance_status = 'NOT_EXAMINED' THEN 1 END) AS not_examined_count,
                       COUNT(CASE WHEN a.attendance_status = 'PENDING_CONFIRMATION' THEN 1 END)
                           AS pending_confirmation_count
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL
                  AND a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                """)
                .param("companyId", companyId)
                .param("examYear", examYear)
                .query((rs, rowNum) -> new Counts(rs.getLong("assignment_count"), rs.getLong("completed_count"),
                        rs.getLong("not_examined_count"), rs.getLong("pending_confirmation_count")))
                .single();
    }

    public List<CorpDashboardResponse.DueSoonEmployee> findDueSoonNotExamined(
            long companyId, short examYear, LocalDate today, LocalDate deadline) {
        return jdbc.sql("""
                SELECT a.id AS assignment_id, e.employee_no, e.name, a.due_on
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL
                  AND a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.attendance_status = 'NOT_EXAMINED'
                  AND a.due_on BETWEEN :today AND :deadline
                ORDER BY a.due_on, e.employee_no, e.id
                """)
                .param("companyId", companyId)
                .param("examYear", examYear)
                .param("today", today)
                .param("deadline", deadline)
                .query((rs, rowNum) -> new CorpDashboardResponse.DueSoonEmployee(rs.getLong("assignment_id"),
                        rs.getString("employee_no"), rs.getString("name"), rs.getObject("due_on", LocalDate.class)))
                .list();
    }

    public List<CorpDashboardResponse.RecentNotification> findRecentNotifications(long companyId, short examYear) {
        return jdbc.sql("""
                SELECT n.id, n.title, d.delivery_status, d.attempted_at
                FROM notifications n
                  LEFT JOIN follow_up_cases c ON c.id = n.follow_up_case_id
                  JOIN exam_assignments a ON a.id = COALESCE(n.exam_assignment_id, c.exam_assignment_id)
                  JOIN employees e ON e.id = a.employee_id
                  JOIN notification_deliveries d ON d.id = (
                      SELECT d2.id FROM notification_deliveries d2
                      WHERE d2.notification_id = n.id
                      ORDER BY d2.attempted_at DESC, d2.id DESC
                      LIMIT 1
                  )
                WHERE e.company_id = :companyId AND e.ended_at IS NULL
                  AND a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY d.attempted_at DESC, d.id DESC
                LIMIT :limit
                """)
                .param("companyId", companyId)
                .param("examYear", examYear)
                .param("limit", RECENT_NOTIFICATION_LIMIT)
                .query((rs, rowNum) -> new CorpDashboardResponse.RecentNotification(rs.getLong("id"),
                        rs.getString("title"), DeliveryStatus.valueOf(rs.getString("delivery_status")),
                        UtcTimes.toInstant(rs.getObject("attempted_at", LocalDateTime.class))))
                .list();
    }
}
