package com.teamwell.backend.dashboard;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 내 건강 대시보드의 조회 쿼리 모음(API-EMP-001). 모두 직원 한 명(employeeId)의 자료만 읽는다.
 * 여러 테이블을 묶어 세는 집계라 엔티티 대신 쿼리로 읽는다. 시각은 DB의 UTC 값이다.
 */
@Repository
public class MyDashboardRepository {

    private final JdbcClient jdbc;

    public MyDashboardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 해당 연도의 정기검진. DB가 직원당 연 1건만 허용한다. */
    public Optional<MyDashboardResponse.CurrentExam> findRegularExam(long employeeId, int examYear) {
        return jdbc.sql("""
                SELECT id, attendance_status, due_on FROM exam_assignments
                WHERE employee_id = :employeeId AND exam_year = :examYear AND exam_type = 'REGULAR'
                """)
                .param("employeeId", employeeId).param("examYear", examYear)
                .query((rs, rowNum) -> new MyDashboardResponse.CurrentExam(rs.getLong("id"),
                        AttendanceStatus.valueOf(rs.getString("attendance_status")),
                        rs.getObject("due_on", LocalDate.class)))
                .optional();
    }

    /**
     * 관리 중인 사후관리 건수와 그 건들의 실천 항목 수.
     * 안내 전(PENDING) 건은 직원이 아직 안내를 받지 않았고 지정이 취소될 수도 있어 세지 않는다.
     */
    public MyDashboardResponse.FollowUp summarizeActiveFollowUps(long employeeId) {
        // 항목이 여러 개면 건이 여러 줄로 늘어나므로 건수는 DISTINCT로 센다.
        return jdbc.sql("""
                SELECT COUNT(DISTINCT c.id) AS active_case_count,
                       COUNT(i.id) AS checklist_total,
                       COUNT(i.completed_at) AS checklist_completed
                FROM follow_up_cases c
                  LEFT JOIN follow_up_checklist_items i ON i.follow_up_case_id = c.id
                WHERE c.employee_id = :employeeId AND c.status = 'IN_PROGRESS'
                """)
                .param("employeeId", employeeId)
                .query((rs, rowNum) -> new MyDashboardResponse.FollowUp(rs.getInt("active_case_count"),
                        rs.getInt("checklist_total"), rs.getInt("checklist_completed")))
                .single();
    }

    /** nowUtc 이후의 예정 상담 중 가장 가까운 것. 완료·취소된 상담은 뺀다. */
    public Optional<MyDashboardResponse.NextConsultation> findNextConsultation(long employeeId,
            LocalDateTime nowUtc) {
        return jdbc.sql("""
                SELECT s.id, s.scheduled_at, s.location
                FROM follow_up_consultations s
                  JOIN follow_up_cases c ON c.id = s.follow_up_case_id
                WHERE c.employee_id = :employeeId AND s.scheduled_at >= :now
                  AND s.completed_at IS NULL AND s.canceled_at IS NULL
                ORDER BY s.scheduled_at, s.id
                LIMIT 1
                """)
                .param("employeeId", employeeId).param("now", nowUtc)
                .query((rs, rowNum) -> new MyDashboardResponse.NextConsultation(rs.getLong("id"),
                        UtcTimes.toInstant(rs.getObject("scheduled_at", LocalDateTime.class)),
                        rs.getString("location")))
                .optional();
    }

    /**
     * 읽지 않은 알림 수. 받는 사람은 알림에 연결된 검진 건 또는 사후관리 건의 직원이다.
     * 내 알림 목록(API-COMMON-001)과 같이 발송에 성공한 적이 있는 알림만 센다.
     */
    public long countUnreadNotifications(long employeeId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM notifications n
                WHERE n.read_at IS NULL
                  AND (n.exam_assignment_id IN (SELECT id FROM exam_assignments WHERE employee_id = :employeeId)
                    OR n.follow_up_case_id IN (SELECT id FROM follow_up_cases WHERE employee_id = :employeeId))
                  AND EXISTS (SELECT 1 FROM notification_deliveries d
                               WHERE d.notification_id = n.id AND d.delivery_status = 'SENT')
                """)
                .param("employeeId", employeeId)
                .query(Long.class).single();
    }
}
