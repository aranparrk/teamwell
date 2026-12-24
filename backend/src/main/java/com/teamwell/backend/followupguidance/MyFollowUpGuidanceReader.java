package com.teamwell.backend.followupguidance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.followup.FollowUpStatus;
import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 임직원 본인의 사후관리 안내와 실천 항목을 읽고 쓴다(API-EMP-011~013). 모든 시각은 DB의 UTC 값이다.
 * 누구의 자료인지는 항상 로그인한 계정의 직원(employeeId)으로 거른다.
 * 발송에 성공한 적이 없는 안내는 직원이 받은 것이 아니므로 어디에도 나오지 않는다.
 */
@Component
public class MyFollowUpGuidanceReader {

    /** 안내 한 건의 본체. 체크리스트는 caseId로 따로 읽는다. */
    public record DetailRow(Long notificationId, Long caseId, FollowUpStatus caseStatus, String title, String body,
            Instant sentAt) {
    }

    /** 완료 여부를 바꿀 실천 항목의 지금 상태. */
    public record ChecklistItemState(FollowUpStatus caseStatus, Instant completedAt) {
    }

    // sent_at은 처음 발송에 성공한 시각이다. 보건 담당자 화면(FollowUpGuidanceReader)과 같은 기준이다.
    private static final String FROM_MINE = """
            FROM notifications n
              JOIN follow_up_cases c ON c.id = n.follow_up_case_id
              JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                    FROM notification_deliveries WHERE delivery_status = 'SENT'
                    GROUP BY notification_id) s ON s.notification_id = n.id
            WHERE n.notification_type = 'FOLLOW_UP_GUIDANCE' AND c.employee_id = :employeeId
            """;

    // 빈 검색어는 항상 1을 돌려주므로 조건 없음과 같다. %와 _는 글자 그대로 찾는다.
    private static final String TITLE_CONTAINS = " AND LOCATE(LOWER(:keyword), LOWER(n.title)) > 0\n";

    private final JdbcClient jdbc;

    public MyFollowUpGuidanceReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long count(long employeeId, String keyword) {
        return jdbc.sql("SELECT COUNT(*) " + FROM_MINE + TITLE_CONTAINS)
                .param("employeeId", employeeId).param("keyword", keyword)
                .query(Long.class).single();
    }

    /** 받은 안내를 보낸 시각 순으로. 같은 시각이면 ID로 순서를 정한다. */
    public List<MyFollowUpGuidanceListItemResponse> findItems(long employeeId, String keyword, boolean ascending,
            int page, int size) {
        String direction = ascending ? "ASC" : "DESC";
        return jdbc.sql("""
                SELECT n.id, n.follow_up_case_id, n.title, c.status, s.sent_at, n.read_at,
                       (SELECT COUNT(*) FROM follow_up_checklist_items i
                         WHERE i.follow_up_case_id = c.id) AS checklist_total,
                       (SELECT COUNT(i.completed_at) FROM follow_up_checklist_items i
                         WHERE i.follow_up_case_id = c.id) AS checklist_completed
                """ + FROM_MINE + TITLE_CONTAINS
                + "ORDER BY s.sent_at " + direction + ", n.id " + direction + " LIMIT :limit OFFSET :offset")
                .param("employeeId", employeeId).param("keyword", keyword)
                .param("limit", size).param("offset", (long) page * size)
                .query((rs, rowNum) -> new MyFollowUpGuidanceListItemResponse(rs.getLong("id"),
                        rs.getLong("follow_up_case_id"), rs.getString("title"),
                        FollowUpStatus.valueOf(rs.getString("status")), time(rs, "sent_at"), time(rs, "read_at"),
                        rs.getInt("checklist_total"), rs.getInt("checklist_completed")))
                .list();
    }

    /** 받은 안내 한 건. 없거나 못 받았거나 다른 사람의 안내면 비어 있다. */
    public Optional<DetailRow> findDetail(long employeeId, long notificationId) {
        return jdbc.sql("SELECT n.id, n.follow_up_case_id, c.status, n.title, n.body, s.sent_at " + FROM_MINE
                + " AND n.id = :notificationId")
                .param("employeeId", employeeId).param("notificationId", notificationId)
                .query((rs, rowNum) -> new DetailRow(rs.getLong("id"), rs.getLong("follow_up_case_id"),
                        FollowUpStatus.valueOf(rs.getString("status")), rs.getString("title"),
                        rs.getString("body"), time(rs, "sent_at")))
                .optional();
    }

    /** 사후관리 건의 실천 항목을 순서대로. 본인 건인지는 부르는 쪽이 먼저 확인한다. */
    public List<MyFollowUpGuidanceDetailResponse.ChecklistItem> findChecklistItems(long caseId) {
        return jdbc.sql("""
                SELECT id, sort_order, item_text, completed_at FROM follow_up_checklist_items
                WHERE follow_up_case_id = :caseId ORDER BY sort_order
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> new MyFollowUpGuidanceDetailResponse.ChecklistItem(rs.getLong("id"),
                        rs.getInt("sort_order"), rs.getString("item_text"), time(rs, "completed_at")))
                .list();
    }

    /**
     * 본인의 실천 항목 하나를 사후관리 건과 함께 잠그고(SELECT ... FOR UPDATE) 읽는다.
     * 보건 담당자의 관리 완료·지정 취소도 건 행을 잠그므로, 닫힌 뒤에 체크가 저장되는 일이 없다.
     */
    public Optional<ChecklistItemState> findChecklistItemForUpdate(long employeeId, long itemId) {
        return jdbc.sql("""
                SELECT c.status, i.completed_at
                FROM follow_up_checklist_items i
                  JOIN follow_up_cases c ON c.id = i.follow_up_case_id
                WHERE i.id = :itemId AND c.employee_id = :employeeId
                FOR UPDATE
                """)
                .param("itemId", itemId).param("employeeId", employeeId)
                .query((rs, rowNum) -> new ChecklistItemState(FollowUpStatus.valueOf(rs.getString("status")),
                        time(rs, "completed_at")))
                .optional();
    }

    /** 완료 시각을 바꾼다. null이면 완료를 해제한다. */
    public void updateCompletedAt(long itemId, LocalDateTime completedAtUtc) {
        jdbc.sql("UPDATE follow_up_checklist_items SET completed_at = :completedAt WHERE id = :itemId")
                .param("completedAt", completedAtUtc).param("itemId", itemId)
                .update();
    }

    private static Instant time(ResultSet rs, String column) throws SQLException {
        return UtcTimes.toInstant(rs.getObject(column, LocalDateTime.class));
    }
}
