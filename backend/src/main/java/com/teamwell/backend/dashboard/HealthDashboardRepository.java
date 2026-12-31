package com.teamwell.backend.dashboard;

import com.teamwell.backend.followupguidance.FollowUpGuidanceReader;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 대시보드 숫자를 세는 조회 쿼리 모음. 모두 같은 기업의 재직 직원(employees.ended_at IS NULL)만 센다.
 * 여러 테이블을 묶어 세는 집계라 엔티티 대신 쿼리로 읽는다. 시각은 DB의 UTC 값이다.
 */
@Repository
public class HealthDashboardRepository {

    private static final String ACTIVE_CASES = """
            FROM follow_up_cases c
              JOIN employees e ON e.id = c.employee_id
              JOIN exam_assignments a ON a.id = c.exam_assignment_id
            WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
            """;

    /** 최근 발송한 안내에 쓰는 한 줄. */
    record GuidanceRow(Long notificationId, String employeeName, String title, Instant sentAt,
            Instant readAt) {
    }

    private final JdbcClient jdbc;

    public HealthDashboardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 정기검진 대상 수(결과지를 안 낸 대상 포함). */
    public long countRegularAssignments(long companyId, short examYear) {
        return count("""
                SELECT COUNT(*) FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
                  AND a.exam_type = 'REGULAR'
                """, companyId, examYear);
    }

    /** 결과지를 한 번도 내지 않은 정기검진 대상 수. */
    public long countRegularNotSubmitted(long companyId, short examYear) {
        return count("""
                SELECT COUNT(*) FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
                  AND a.exam_type = 'REGULAR'
                  AND NOT EXISTS (SELECT 1 FROM exam_submissions s WHERE s.exam_assignment_id = a.id)
                """, companyId, examYear);
    }

    /** 상태가 status인 사후관리 건 수. */
    public long countCasesByStatus(long companyId, short examYear, String status) {
        return jdbc.sql("SELECT COUNT(*) " + ACTIVE_CASES + " AND c.status = :status")
                .param("companyId", companyId).param("examYear", examYear).param("status", status)
                .query(Long.class).single();
    }

    /** 안내 전·관리 중 건의 초안 중, 발송에 한 번도 성공하지 않은 초안 수. */
    public long countUnsentDrafts(long companyId, short examYear) {
        return count("""
                SELECT COUNT(*) FROM follow_up_drafts d
                  JOIN follow_up_cases c ON c.id = d.follow_up_case_id
                  JOIN employees e ON e.id = c.employee_id
                  JOIN exam_assignments a ON a.id = c.exam_assignment_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
                  AND c.status IN ('PENDING', 'IN_PROGRESS')
                  AND NOT EXISTS (
                    SELECT 1 FROM notifications n
                      JOIN notification_deliveries nd ON nd.notification_id = n.id
                    WHERE n.follow_up_draft_id = d.id AND nd.delivery_status = 'SENT')
                """, companyId, examYear);
    }

    /** 처음 발송에 성공한 시각이 cutoff 이전인데 아직 열지 않은 사후관리 안내 수. */
    public long countUnreadGuidancesSentBefore(long companyId, short examYear, LocalDateTime cutoff) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM notifications n
                  JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                        FROM notification_deliveries WHERE delivery_status = 'SENT'
                        GROUP BY notification_id) s ON s.notification_id = n.id
                  JOIN follow_up_cases c ON c.id = n.follow_up_case_id
                  JOIN employees e ON e.id = c.employee_id
                  JOIN exam_assignments a ON a.id = c.exam_assignment_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
                  AND n.notification_type = 'FOLLOW_UP_GUIDANCE' AND n.read_at IS NULL
                  AND s.sent_at <= :cutoff
                """ + FollowUpGuidanceReader.LATEST_IN_PROGRESS_CONDITION)
                .param("companyId", companyId).param("examYear", examYear).param("cutoff", cutoff)
                .query(Long.class).single();
    }

    /** 처음 발송에 성공한 시각이 최근인 사후관리 안내 limit건. */
    List<GuidanceRow> findRecentGuidances(long companyId, short examYear, int limit) {
        return jdbc.sql("""
                SELECT n.id, e.name, n.title, n.read_at, s.sent_at
                FROM notifications n
                  JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                        FROM notification_deliveries WHERE delivery_status = 'SENT'
                        GROUP BY notification_id) s ON s.notification_id = n.id
                  JOIN follow_up_cases c ON c.id = n.follow_up_case_id
                  JOIN employees e ON e.id = c.employee_id
                  JOIN exam_assignments a ON a.id = c.exam_assignment_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL AND a.exam_year = :examYear
                  AND n.notification_type = 'FOLLOW_UP_GUIDANCE'
                ORDER BY s.sent_at DESC, n.id DESC
                LIMIT :limit
                """)
                .param("companyId", companyId).param("examYear", examYear).param("limit", limit)
                .query((rs, rowNum) -> new GuidanceRow(rs.getLong("id"), rs.getString("name"),
                        rs.getString("title"), UtcTimes.toInstant(rs.getObject("sent_at", LocalDateTime.class)),
                        UtcTimes.toInstant(rs.getObject("read_at", LocalDateTime.class))))
                .list();
    }

    private long count(String sql, long companyId, short examYear) {
        return jdbc.sql(sql).param("companyId", companyId).param("examYear", examYear)
                .query(Long.class).single();
    }
}
