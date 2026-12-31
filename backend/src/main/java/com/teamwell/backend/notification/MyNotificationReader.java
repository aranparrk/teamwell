package com.teamwell.backend.notification;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 직원 본인이 받은 알림을 읽고 읽은 시각을 적는다(API-COMMON-001, 002). 모든 시각은 DB의 UTC 값이다.
 * 알림 표에는 받는 사람 칸이 없어서, 연결된 검진 건이나 사후관리 건의 직원을 받는 사람으로 본다.
 * 발송에 성공한 적이 없는 알림은 받은 것이 아니므로 어디에도 나오지 않는다.
 */
@Component
public class MyNotificationReader {

    /** 읽음 처리할 알림의 지금 상태. 안 읽었으면 readAt이 null이다. */
    public record ReadState(Instant readAt) {
    }

    // 알림은 검진 건과 사후관리 건 중 하나에만 연결된다(chk_notifications_source).
    private static final String FROM_MINE = """
            FROM notifications n
              LEFT JOIN exam_assignments a ON a.id = n.exam_assignment_id
              LEFT JOIN follow_up_cases c ON c.id = n.follow_up_case_id
              LEFT JOIN accounts sender_account ON sender_account.id = n.created_by_account_id
              LEFT JOIN employees sender ON sender.id = sender_account.employee_id
              JOIN (SELECT notification_id, MIN(attempted_at) AS sent_at
                    FROM notification_deliveries WHERE delivery_status = 'SENT'
                    GROUP BY notification_id) s ON s.notification_id = n.id
            WHERE (a.employee_id = :employeeId OR c.employee_id = :employeeId)
            """;

    private static final String UNREAD = " AND n.read_at IS NULL\n";

    private final JdbcClient jdbc;

    public MyNotificationReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long count(long employeeId, boolean unreadOnly) {
        return jdbc.sql("SELECT COUNT(*) " + FROM_MINE + (unreadOnly ? UNREAD : ""))
                .param("employeeId", employeeId)
                .query(Long.class).single();
    }

    /** 받은 알림을 최신순으로. 같은 시각이면 나중에 만든 알림이 먼저다. */
    public List<NotificationResponse> findItems(long employeeId, boolean unreadOnly, int page, int size) {
        return jdbc.sql("""
                SELECT n.id, n.notification_type, n.title, n.body, s.sent_at, n.read_at,
                       sender.name AS sender_name, sender.department AS sender_department,
                       n.exam_assignment_id, n.follow_up_case_id
                """ + FROM_MINE + (unreadOnly ? UNREAD : "")
                + "ORDER BY s.sent_at DESC, n.id DESC LIMIT :limit OFFSET :offset")
                .param("employeeId", employeeId)
                .param("limit", size).param("offset", (long) page * size)
                .query((rs, rowNum) -> new NotificationResponse(rs.getLong("id"),
                        NotificationType.valueOf(rs.getString("notification_type")), rs.getString("title"),
                        rs.getString("body"), rs.getString("sender_name"), rs.getString("sender_department"),
                        time(rs, "sent_at"), time(rs, "read_at"),
                        rs.getObject("exam_assignment_id", Long.class),
                        rs.getObject("follow_up_case_id", Long.class)))
                .list();
    }

    /**
     * 본인 알림 한 건을 잠그고(SELECT ... FOR UPDATE) 읽는다. 없거나 못 받았거나 다른 사람의 알림이면 비어 있다.
     * 두 화면이 동시에 읽음 처리해도 뒤에 온 쪽은 앞에서 적은 시각을 보므로 처음 읽은 시각이 바뀌지 않는다.
     */
    public Optional<ReadState> findForUpdate(long employeeId, long notificationId) {
        return jdbc.sql("SELECT n.read_at " + FROM_MINE + " AND n.id = :notificationId FOR UPDATE OF n")
                .param("employeeId", employeeId).param("notificationId", notificationId)
                .query((rs, rowNum) -> new ReadState(time(rs, "read_at")))
                .optional();
    }

    public void updateReadAt(long notificationId, LocalDateTime readAtUtc) {
        jdbc.sql("UPDATE notifications SET read_at = :readAt WHERE id = :notificationId")
                .param("readAt", readAtUtc).param("notificationId", notificationId)
                .update();
    }

    private static Instant time(ResultSet rs, String column) throws SQLException {
        return UtcTimes.toInstant(rs.getObject(column, LocalDateTime.class));
    }
}
