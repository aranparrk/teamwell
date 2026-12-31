package com.teamwell.backend.notification;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 알림을 받을 직원의 로그인 계정을 찾는다. 받는 사람은 연결된 검진 건이나 사후관리 건의 직원이다.
 */
@Component
public class NotificationRecipientReader {

    private final JdbcClient jdbc;

    public NotificationRecipientReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 아직 가입하지 않았거나 퇴사한 직원이면 비어 있다. */
    public Optional<Long> findAccountId(Notification notification) {
        return jdbc.sql("""
                SELECT ac.id FROM accounts ac
                  JOIN employees e ON e.id = ac.employee_id
                WHERE e.ended_at IS NULL
                  AND e.id = COALESCE(
                    (SELECT a.employee_id FROM exam_assignments a WHERE a.id = :assignmentId),
                    (SELECT c.employee_id FROM follow_up_cases c WHERE c.id = :caseId))
                """)
                .param("assignmentId", notification.getExamAssignmentId())
                .param("caseId", notification.getFollowUpCaseId())
                .query(Long.class).optional();
    }
}
