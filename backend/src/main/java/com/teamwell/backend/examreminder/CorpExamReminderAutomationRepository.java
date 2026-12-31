package com.teamwell.backend.examreminder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 마감일이 가까운 정기검진 자동 독려 대상을 조회하고 잠근다. */
@Repository
class CorpExamReminderAutomationRepository {

    private final JdbcClient jdbc;

    CorpExamReminderAutomationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Long> findCandidates(short examYear, List<LocalDate> dueDates) {
        if (dueDates.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT a.id
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE a.exam_year = :examYear AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.due_on IN (:dueDates) AND a.attendance_status = 'NOT_EXAMINED'
                  AND e.ended_at IS NULL
                ORDER BY a.id
                """)
                .param("examYear", examYear)
                .param("dueDates", dueDates)
                .query(Long.class)
                .list();
    }

    boolean lockIfEligible(long assignmentId, short examYear, List<LocalDate> dueDates) {
        if (dueDates.isEmpty()) {
            return false;
        }
        return jdbc.sql("""
                SELECT a.id
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE a.id = :assignmentId AND a.exam_year = :examYear
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND a.due_on IN (:dueDates) AND a.attendance_status = 'NOT_EXAMINED'
                  AND e.ended_at IS NULL
                FOR UPDATE
                """)
                .param("assignmentId", assignmentId)
                .param("examYear", examYear)
                .param("dueDates", dueDates)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    boolean hasReminderCreatedDuring(long assignmentId, LocalDateTime startUtc, LocalDateTime endUtc) {
        return jdbc.sql("""
                SELECT COUNT(*)
                FROM notifications n
                  JOIN exam_assignments a ON a.id = n.exam_assignment_id
                WHERE n.exam_assignment_id = :assignmentId AND n.notification_type = 'EXAM_REMINDER'
                  AND a.exam_type = 'REGULAR' AND a.round_no = 1
                  AND n.created_at >= :startUtc AND n.created_at < :endUtc
                """)
                .param("assignmentId", assignmentId)
                .param("startUtc", startUtc)
                .param("endUtc", endUtc)
                .query(Long.class)
                .single() > 0;
    }
}
