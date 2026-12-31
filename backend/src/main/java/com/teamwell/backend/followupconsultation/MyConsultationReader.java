package com.teamwell.backend.followupconsultation;

import java.time.LocalDateTime;
import java.util.List;

import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 임직원 본인의 상담 일정을 읽는다(API-EMP-014). 모든 시각은 DB의 UTC 값이다.
 * 누구의 상담인지는 항상 로그인한 계정의 직원(employeeId)으로 거른다.
 */
@Component
public class MyConsultationReader {

    private static final String MINE = """
            FROM (SELECT s.id, s.follow_up_case_id, s.scheduled_at, s.location,
                         CASE WHEN s.canceled_at IS NOT NULL THEN 'CANCELED'
                              WHEN s.completed_at IS NOT NULL THEN 'COMPLETED'
                              ELSE 'SCHEDULED' END AS status
                  FROM follow_up_consultations s
                    JOIN follow_up_cases c ON c.id = s.follow_up_case_id
                  WHERE c.employee_id = :employeeId) mine
            WHERE (:status IS NULL OR mine.status = :status)
            """;

    private final JdbcClient jdbc;

    public MyConsultationReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** status가 null이면 모든 상태를 센다. */
    public long count(long employeeId, ConsultationStatus status) {
        return jdbc.sql("SELECT COUNT(*) " + MINE)
                .param("employeeId", employeeId).param("status", name(status))
                .query(Long.class).single();
    }

    /** 상담 시각 순으로. 같은 시각이면 ID로 순서를 정한다. status가 null이면 모든 상태를 준다. */
    public List<MyConsultationListItemResponse> findItems(long employeeId, ConsultationStatus status,
            boolean ascending, int page, int size) {
        String direction = ascending ? "ASC" : "DESC";
        return jdbc.sql("SELECT mine.id, mine.follow_up_case_id, mine.scheduled_at, mine.location, mine.status "
                + MINE + "ORDER BY mine.scheduled_at " + direction + ", mine.id " + direction
                + " LIMIT :limit OFFSET :offset")
                .param("employeeId", employeeId).param("status", name(status))
                .param("limit", size).param("offset", (long) page * size)
                .query((rs, rowNum) -> new MyConsultationListItemResponse(rs.getLong("id"),
                        rs.getLong("follow_up_case_id"),
                        UtcTimes.toInstant(rs.getObject("scheduled_at", LocalDateTime.class)),
                        rs.getString("location"), ConsultationStatus.valueOf(rs.getString("status"))))
                .list();
    }

    private static String name(ConsultationStatus status) {
        return status == null ? null : status.name();
    }
}
