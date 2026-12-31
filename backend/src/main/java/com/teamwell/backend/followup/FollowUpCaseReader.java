package com.teamwell.backend.followup;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 사후관리 건에 딸린 기록(초안, 안내, 추가검진, 상담, 체크리스트)을 읽는다. 읽기 전용이다.
 * 안내·초안·상담·체크리스트는 이 작업에서 만들지 않고(후속 API) 읽기만 하므로 엔티티 없이 조회 쿼리로 가져온다.
 * 모든 시각은 DB의 UTC 값이다.
 */
@Component
public class FollowUpCaseReader {

    /** 사후관리 건에 딸린 추가검진 한 차수. submissionId는 아직 아무것도 안 냈으면 null. */
    public record AdditionalExamRow(Long caseId, Long assignmentId, Integer roundNo, LocalDate dueOn,
            Long submissionId) {
    }

    private final JdbcClient jdbc;

    public FollowUpCaseReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 사후관리 건마다 마지막 안내 발송 성공 시각. 성공한 적이 없는 건은 맵에 없다. */
    public Map<Long, Instant> lastSentAt(Collection<Long> caseIds) {
        if (caseIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Instant> result = new HashMap<>();
        jdbc.sql("""
                SELECT n.follow_up_case_id AS case_id, MAX(d.attempted_at) AS sent_at
                FROM notifications n
                  JOIN notification_deliveries d ON d.notification_id = n.id
                WHERE n.notification_type = 'FOLLOW_UP_GUIDANCE'
                  AND d.delivery_status = 'SENT'
                  AND n.follow_up_case_id IN (:caseIds)
                GROUP BY n.follow_up_case_id
                """)
                .param("caseIds", caseIds)
                .query((rs, rowNum) -> {
                    result.put(rs.getLong("case_id"), time(rs, "sent_at"));
                    return null;
                }).list();
        return result;
    }

    /** 사후관리 건들이 요청한 추가검진을 차수 순으로. */
    public List<AdditionalExamRow> additionalExams(Collection<Long> caseIds) {
        if (caseIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT a.source_follow_up_case_id AS case_id, a.id AS assignment_id, a.round_no, a.due_on,
                       (SELECT s.id FROM exam_submissions s WHERE s.exam_assignment_id = a.id
                         ORDER BY s.submitted_at DESC, s.id DESC LIMIT 1) AS submission_id
                FROM exam_assignments a
                WHERE a.exam_type = 'ADDITIONAL' AND a.source_follow_up_case_id IN (:caseIds)
                ORDER BY a.round_no ASC, a.id ASC
                """)
                .param("caseIds", caseIds)
                .query((rs, rowNum) -> new AdditionalExamRow(rs.getLong("case_id"), rs.getLong("assignment_id"),
                        rs.getInt("round_no"), rs.getObject("due_on", LocalDate.class), nullableLong(rs, "submission_id")))
                .list();
    }

    public List<FollowUpCaseDetailResponse.Draft> drafts(Long caseId) {
        return jdbc.sql("""
                SELECT d.id, d.created_at, d.reviewed_at,
                       CASE WHEN EXISTS (
                           SELECT 1 FROM notifications n
                             JOIN notification_deliveries nd ON nd.notification_id = n.id
                           WHERE n.follow_up_draft_id = d.id AND nd.delivery_status = 'SENT'
                       ) THEN 1 ELSE 0 END AS sent
                FROM follow_up_drafts d
                WHERE d.follow_up_case_id = :caseId
                ORDER BY d.id
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> new FollowUpCaseDetailResponse.Draft(rs.getLong("id"),
                        time(rs, "created_at"), time(rs, "reviewed_at"), rs.getInt("sent") == 1))
                .list();
    }

    public List<FollowUpCaseDetailResponse.Guidance> guidances(Long caseId) {
        return jdbc.sql("""
                SELECT n.id, n.title, n.read_at,
                       (SELECT d.delivery_status FROM notification_deliveries d WHERE d.notification_id = n.id
                         ORDER BY d.attempted_at DESC, d.id DESC LIMIT 1) AS delivery_status,
                       (SELECT MIN(d.attempted_at) FROM notification_deliveries d
                         WHERE d.notification_id = n.id AND d.delivery_status = 'SENT') AS sent_at
                FROM notifications n
                WHERE n.follow_up_case_id = :caseId AND n.notification_type = 'FOLLOW_UP_GUIDANCE'
                ORDER BY n.id
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> new FollowUpCaseDetailResponse.Guidance(rs.getLong("id"),
                        rs.getString("title"), rs.getString("delivery_status"), time(rs, "sent_at"),
                        time(rs, "read_at")))
                .list();
    }

    public List<FollowUpCaseDetailResponse.Consultation> consultations(Long caseId) {
        return jdbc.sql("""
                SELECT id, scheduled_at, location, completed_at, canceled_at, completion_note
                FROM follow_up_consultations
                WHERE follow_up_case_id = :caseId
                ORDER BY scheduled_at, id
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> new FollowUpCaseDetailResponse.Consultation(rs.getLong("id"),
                        time(rs, "scheduled_at"), rs.getString("location"), time(rs, "completed_at"),
                        time(rs, "canceled_at"), rs.getString("completion_note")))
                .list();
    }

    public List<FollowUpCaseDetailResponse.ChecklistItem> checklistItems(Long caseId) {
        return jdbc.sql("""
                SELECT id, sort_order, item_text, completed_at
                FROM follow_up_checklist_items
                WHERE follow_up_case_id = :caseId
                ORDER BY sort_order
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> new FollowUpCaseDetailResponse.ChecklistItem(rs.getLong("id"),
                        rs.getInt("sort_order"), rs.getString("item_text"), time(rs, "completed_at")))
                .list();
    }

    private static Instant time(ResultSet rs, String column) throws SQLException {
        return UtcTimes.toInstant(rs.getObject(column, LocalDateTime.class));
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }
}
