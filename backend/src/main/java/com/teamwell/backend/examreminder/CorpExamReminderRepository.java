package com.teamwell.backend.examreminder;

import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.notification.DeliveryStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 검진 독려 대상과 발송 결과를 회사 범위로 조회한다. */
@Repository
public class CorpExamReminderRepository {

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

    public long countHistory(long companyId) {
        return jdbc.sql("""
                SELECT COUNT(*)
                FROM notifications n
                  JOIN exam_assignments a ON a.id = n.exam_assignment_id
                  JOIN employees e ON e.id = a.employee_id
                  JOIN notification_deliveries d ON d.id = (
                      SELECT d2.id FROM notification_deliveries d2
                      WHERE d2.notification_id = n.id
                      ORDER BY d2.attempted_at DESC, d2.id DESC
                      LIMIT 1
                  )
                WHERE n.notification_type = 'EXAM_REMINDER'
                  AND e.company_id = :companyId
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                """)
                .param("companyId", companyId)
                .query(Long.class)
                .single();
    }

    public List<CorpExamReminderPageResponse.Item> findHistory(long companyId, int page, int size) {
        return jdbc.sql("""
                SELECT n.id AS notification_id, a.id AS assignment_id, e.id AS employee_id,
                       e.employee_no, e.name AS employee_name, d.delivery_status, d.failure_reason,
                       n.read_at, n.created_by_account_id IS NULL AS automatic, d.attempted_at AS sent_at
                FROM notifications n
                  JOIN exam_assignments a ON a.id = n.exam_assignment_id
                  JOIN employees e ON e.id = a.employee_id
                  JOIN notification_deliveries d ON d.id = (
                      SELECT d2.id FROM notification_deliveries d2
                      WHERE d2.notification_id = n.id
                      ORDER BY d2.attempted_at DESC, d2.id DESC
                      LIMIT 1
                  )
                WHERE n.notification_type = 'EXAM_REMINDER'
                  AND e.company_id = :companyId
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                ORDER BY d.attempted_at DESC, d.id DESC
                LIMIT :limit OFFSET :offset
                """)
                .param("companyId", companyId)
                .param("limit", size)
                .param("offset", (long) page * size)
                .query((rs, rowNum) -> new CorpExamReminderPageResponse.Item(
                        rs.getLong("notification_id"), rs.getLong("assignment_id"), rs.getLong("employee_id"),
                        rs.getString("employee_no"), rs.getString("employee_name"),
                        DeliveryStatus.valueOf(rs.getString("delivery_status")), rs.getString("failure_reason"),
                        UtcTimes.toInstant(rs.getObject("read_at", LocalDateTime.class)),
                        rs.getBoolean("automatic"),
                        UtcTimes.toInstant(rs.getObject("sent_at", LocalDateTime.class))))
                .list();
    }
}
