package com.teamwell.backend.examreminder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 추가검진 재안내에 필요한 값을 읽는다(API-HEALTH-019). 퇴사한 직원의 건은 항상 뺀다.
 */
@Component
public class ExamReminderReader {

    /** 추가검진 결과지 제출 상태. 반려된 뒤 다시 낸 결과지가 있으면 그 최신 결과지를 따른다. */
    enum SubmissionState {
        /** 낸 적이 없다. */
        NONE,
        /** 최신 결과지가 반려되었고 아직 다시 내지 않았다. */
        REJECTED,
        /** 냈고 반려되지 않았다(추출 중·검수 대기·승인). */
        SUBMITTED
    }

    /** 재직 직원의 추가검진 한 건. */
    record Target(Long assignmentId, Long caseId, Long companyId, String employeeName, LocalDate dueOn,
            SubmissionState submission) {
    }

    private final JdbcClient jdbc;

    public ExamReminderReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 없거나 추가검진이 아니거나 퇴사자의 건이면 비어 있다. 기업은 부르는 쪽이 companyId로 확인한다. */
    Optional<Target> find(long assignmentId) {
        return jdbc.sql("""
                SELECT a.id, a.source_follow_up_case_id, a.due_on, e.company_id, e.name,
                       (SELECT s.id FROM exam_submissions s WHERE s.exam_assignment_id = a.id
                         ORDER BY s.submitted_at DESC, s.id DESC LIMIT 1) AS submission_id,
                       (SELECT r.action FROM exam_submission_reviews r
                         WHERE r.exam_submission_id = (SELECT s.id FROM exam_submissions s
                           WHERE s.exam_assignment_id = a.id ORDER BY s.submitted_at DESC, s.id DESC LIMIT 1)
                         ORDER BY r.id DESC LIMIT 1) AS review_action
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                WHERE a.id = :assignmentId AND a.exam_type = 'ADDITIONAL' AND e.ended_at IS NULL
                """)
                .param("assignmentId", assignmentId)
                .query((rs, rowNum) -> {
                    SubmissionState state = SubmissionState.SUBMITTED;
                    if (rs.getObject("submission_id") == null) {
                        state = SubmissionState.NONE;
                    } else if ("REJECTED".equals(rs.getString("review_action"))) {
                        state = SubmissionState.REJECTED;
                    }
                    return new Target(rs.getLong("id"), rs.getLong("source_follow_up_case_id"),
                            rs.getLong("company_id"), rs.getString("name"),
                            rs.getObject("due_on", LocalDate.class), state);
                })
                .optional();
    }

    /**
     * 자동 알림을 살펴볼 추가검진. 기한이 지났고, 결과지를 한 번도 내지 않았고(반려 뒤 미제출도 낸 것으로 본다),
     * 사후관리가 관리 중이며, 자동 알림이 아직 성공하지 않은 것이다.
     * 자동 알림은 만든 사람이 없는 추가검진 재안내로 구분한다. 재시도를 다 쓴 것도 뺀다.
     *
     * @param maxAttempts  자동 알림 한 건의 최대 발송 시도 횟수
     * @param assignmentId 이 한 건만 볼 때의 ID. 전체를 볼 때는 null
     */
    List<Long> findAutomaticCandidates(LocalDate today, int maxAttempts, Long assignmentId) {
        return jdbc.sql("""
                SELECT a.id
                FROM exam_assignments a
                  JOIN employees e ON e.id = a.employee_id
                  JOIN follow_up_cases c ON c.id = a.source_follow_up_case_id
                WHERE a.exam_type = 'ADDITIONAL' AND a.due_on < :today
                  AND e.ended_at IS NULL AND c.status = 'IN_PROGRESS'
                  AND NOT EXISTS (SELECT 1 FROM exam_submissions s WHERE s.exam_assignment_id = a.id)
                  AND NOT EXISTS (
                    SELECT 1 FROM notifications n
                      JOIN notification_deliveries d ON d.notification_id = n.id
                    WHERE n.exam_assignment_id = a.id AND n.notification_type = 'EXAM_REMINDER'
                      AND n.created_by_account_id IS NULL AND d.delivery_status = 'SENT')
                  AND (SELECT COUNT(*) FROM notifications n
                         JOIN notification_deliveries d ON d.notification_id = n.id
                       WHERE n.exam_assignment_id = a.id AND n.notification_type = 'EXAM_REMINDER'
                         AND n.created_by_account_id IS NULL) < :maxAttempts
                  AND (:assignmentId IS NULL OR a.id = :assignmentId)
                ORDER BY a.id
                """)
                .param("today", today).param("maxAttempts", maxAttempts).param("assignmentId", assignmentId)
                .query(Long.class).list();
    }

    /** 이 추가검진에 이미 만든 자동 알림의 ID. */
    Optional<Long> findAutomaticNotificationId(long assignmentId) {
        return jdbc.sql("""
                SELECT id FROM notifications
                WHERE exam_assignment_id = :assignmentId AND notification_type = 'EXAM_REMINDER'
                  AND created_by_account_id IS NULL
                ORDER BY id LIMIT 1
                """)
                .param("assignmentId", assignmentId).query(Long.class).optional();
    }

    boolean isHoliday(LocalDate date) {
        return jdbc.sql("SELECT COUNT(*) FROM holidays WHERE holiday_on = :date")
                .param("date", date).query(Integer.class).single() > 0;
    }
}
