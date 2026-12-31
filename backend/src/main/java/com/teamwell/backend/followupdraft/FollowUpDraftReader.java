package com.teamwell.backend.followupdraft;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.followup.UtcTimes;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 안내 초안 목록과 발송 여부를 읽는다. 읽기 전용이다. 모든 시각은 DB의 UTC 값이다.
 * "발송했다"는 이 초안으로 만든 안내 중 발송에 성공한(SENT) 기록이 하나라도 있다는 뜻이다.
 */
@Component
public class FollowUpDraftReader {

    // 아래 SQL 조각은 모두 고정된 글자다. 사용자 입력은 항상 이름 붙은 매개변수로만 넣는다.
    private static final String SENT_CONDITION = """
            EXISTS (SELECT 1 FROM notifications n
                      JOIN notification_deliveries nd ON nd.notification_id = n.id
                    WHERE n.follow_up_draft_id = d.id AND nd.delivery_status = 'SENT')""";

    /** 목록 한 쪽과 조건에 맞는 전체 건수. */
    public record Page(List<FollowUpDraftListItemResponse> items, long totalCount) {
    }

    private final JdbcClient jdbc;

    public FollowUpDraftReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 같은 기업 재직 직원의 초안을 최신순으로 읽는다.
     *
     * @param unsent true면 발송에 성공한 적 없는 초안 중 안내 전·관리 중 건의 것만
     * @param caseId null이 아니면 그 사후관리 건의 초안만
     */
    public Page list(long companyId, boolean unsent, Long caseId, int page, int size) {
        StringBuilder from = new StringBuilder("""
                FROM follow_up_drafts d
                  JOIN follow_up_cases c ON c.id = d.follow_up_case_id
                  JOIN employees e ON e.id = c.employee_id
                WHERE e.company_id = :companyId AND e.ended_at IS NULL""");
        if (caseId != null) {
            from.append(" AND c.id = :caseId");
        }
        if (unsent) {
            from.append(" AND c.status IN ('PENDING', 'IN_PROGRESS') AND NOT ").append(SENT_CONDITION);
        }

        JdbcClient.StatementSpec countSpec = jdbc.sql("SELECT COUNT(*) " + from).param("companyId", companyId);
        JdbcClient.StatementSpec listSpec = jdbc.sql("SELECT d.id AS draft_id, c.id AS case_id, e.name AS employee_name, "
                + "d.created_at, d.reviewed_at, d.draft_source, CASE WHEN " + SENT_CONDITION + " THEN 1 ELSE 0 END AS sent "
                + from + " ORDER BY d.created_at DESC, d.id DESC LIMIT :size OFFSET :offset")
                .param("companyId", companyId).param("size", size).param("offset", (long) page * size);
        if (caseId != null) {
            countSpec = countSpec.param("caseId", caseId);
            listSpec = listSpec.param("caseId", caseId);
        }

        long totalCount = countSpec.query(Long.class).single();
        List<FollowUpDraftListItemResponse> items = listSpec
                .query((rs, rowNum) -> new FollowUpDraftListItemResponse(rs.getLong("draft_id"), rs.getLong("case_id"),
                        rs.getString("employee_name"),
                        UtcTimes.toInstant(rs.getObject("created_at", LocalDateTime.class)),
                        UtcTimes.toInstant(rs.getObject("reviewed_at", LocalDateTime.class)),
                        rs.getInt("sent") == 1,
                        DraftSource.valueOf(rs.getString("draft_source"))))
                .list();
        return new Page(items, totalCount);
    }

    /** 아직 발송에 성공한 적 없는 직접 작성 안내문. 여러 개면 가장 최근 것. */
    public Optional<Long> findUnsentManualDraftId(long caseId) {
        return jdbc.sql("SELECT d.id FROM follow_up_drafts d "
                + "WHERE d.follow_up_case_id = :caseId AND d.draft_source = 'MANUAL' AND NOT " + SENT_CONDITION
                + " ORDER BY d.id DESC LIMIT 1")
                .param("caseId", caseId)
                .query(Long.class).optional();
    }

    /** 이 초안으로 보낸 안내가 한 번이라도 성공했는지. */
    public boolean isSent(Long draftId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM notifications n
                  JOIN notification_deliveries nd ON nd.notification_id = n.id
                WHERE n.follow_up_draft_id = :draftId AND nd.delivery_status = 'SENT'
                """)
                .param("draftId", draftId)
                .query(Long.class).single() > 0;
    }
}
