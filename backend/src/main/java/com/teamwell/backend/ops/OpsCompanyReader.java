package com.teamwell.backend.ops;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.followup.UtcTimes;
import com.teamwell.backend.ops.dto.CompanyDetailResponse;
import com.teamwell.backend.ops.dto.CompanyListItemResponse;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 운영자의 기업 목록과 상세를 읽는다(API-OPS-007, 008). 모든 시각은 DB의 UTC 값이다.
 * 최초 담당자는 그 기업의 가장 최근 초대를 받은 사람이다.
 */
@Component
public class OpsCompanyReader {

    /**
     * 목록 조건.
     *
     * @param keyword 기업명·기업코드 검색어. 조건이 없으면 null
     * @param businessNumberKeyword 하이픈을 뺀 사업자등록번호 검색어. 번호로 찾지 않으면 null
     * @param now 초대 링크가 만료됐는지 비교할 현재 시각(UTC)
     */
    public record ListFilter(String keyword, String businessNumberKeyword, CompanyStatusFilter status,
            InviteStatusFilter inviteStatus, LocalDateTime now) {
    }

    /*
     * 상태로 거르고 페이지를 나누려면 DB가 상태를 알아야 해서 SQL로 계산한다.
     * 가입 완료는 InvitationResendService, 초대 상태는 CompanyInvitation.invitationStatusAt과 같은 규칙이다.
     * 한쪽을 바꾸면 다른 쪽도 함께 바꾼다.
     */
    private static final String FROM_COMPANIES = """
            FROM (
              SELECT s.*,
                     CASE
                       WHEN s.signup_status = 'COMPLETED' THEN NULL
                       WHEN s.delivery_status IS NULL OR s.delivery_status = 'PENDING'
                         OR s.revoked_at IS NOT NULL THEN 'NOT_SENT'
                       WHEN s.delivery_status = 'FAILED' THEN 'FAILED'
                       WHEN s.expires_at > :now THEN 'SENT'
                       ELSE 'EXPIRED'
                     END AS invitation_status
              FROM (
                SELECT c.id, c.name, c.business_registration_no, c.company_code, c.created_at,
                       e.name AS first_admin_name, e.employee_no AS first_admin_employee_no,
                       i.email AS first_admin_email,
                       i.delivery_status, i.expires_at, i.revoked_at,
                       CASE
                         WHEN c.company_code IS NOT NULL
                           OR EXISTS (SELECT 1 FROM accounts a WHERE a.employee_id = i.employee_id)
                         THEN 'COMPLETED' ELSE 'PENDING'
                       END AS signup_status
                FROM companies c
                  LEFT JOIN company_invitations i ON i.id = (
                    SELECT MAX(ci.id) FROM company_invitations ci
                      JOIN employees ce ON ce.id = ci.employee_id
                    WHERE ce.company_id = c.id)
                  LEFT JOIN employees e ON e.id = i.employee_id
              ) s
            ) t
            """;

    private static final String LIST_WHERE = """
            WHERE (:keyword IS NULL
                   OR LOCATE(:keyword, t.name) > 0
                   OR LOCATE(:keyword, t.company_code) > 0
                   OR LOCATE(:businessNumberKeyword, t.business_registration_no) > 0)
              AND (:status = 'ALL'
                   OR (:status = 'COMPLETED' AND t.signup_status = 'COMPLETED')
                   OR (:status = 'PENDING' AND t.invitation_status = 'SENT')
                   OR (:status = 'INVITE_REQUIRED' AND t.invitation_status <> 'SENT'
                       AND (:inviteStatus = 'ALL' OR t.invitation_status = :inviteStatus)))
            """;

    private final JdbcClient jdbc;

    public OpsCompanyReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 조건에 맞는 전체 기업 수. */
    public long count(ListFilter filter) {
        return bind("SELECT COUNT(*) " + FROM_COMPANIES + LIST_WHERE, filter).query(Long.class).single();
    }

    /** 조건에 맞는 기업 한 페이지. 최근에 등록한 기업이 먼저 온다. */
    public List<CompanyListItemResponse> findPage(ListFilter filter, int page, int size) {
        return bind("SELECT t.* " + FROM_COMPANIES + LIST_WHERE
                + " ORDER BY t.created_at DESC, t.id DESC LIMIT :size OFFSET :offset", filter)
                .param("size", size).param("offset", (long) page * size)
                .query((rs, rowNum) -> toItem(rs))
                .list();
    }

    /**
     * 기업 한 곳의 상세. 없는 기업이면 비어 있다.
     *
     * @param now 초대 링크가 만료됐는지 비교할 현재 시각(UTC)
     */
    public Optional<CompanyDetailResponse> findDetail(Long companyId, LocalDateTime now) {
        return jdbc.sql("SELECT t.* " + FROM_COMPANIES + " WHERE t.id = :companyId")
                .param("companyId", companyId).param("now", now)
                .query((rs, rowNum) -> toDetail(rs))
                .optional();
    }

    private JdbcClient.StatementSpec bind(String sql, ListFilter filter) {
        return jdbc.sql(sql)
                .param("keyword", filter.keyword())
                .param("businessNumberKeyword", filter.businessNumberKeyword())
                .param("status", filter.status().name())
                .param("inviteStatus", filter.inviteStatus().name())
                .param("now", filter.now());
    }

    private static CompanyDetailResponse toDetail(ResultSet rs) throws SQLException {
        String firstAdminName = rs.getString("first_admin_name");
        return new CompanyDetailResponse(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("business_registration_no"),
                rs.getString("company_code"),
                firstAdminName == null ? null : new CompanyDetailResponse.FirstAdmin(
                        firstAdminName, rs.getString("first_admin_email"), rs.getString("first_admin_employee_no")),
                rs.getString("invitation_status"),
                rs.getString("signup_status"),
                UtcTimes.toInstant(rs.getObject("created_at", LocalDateTime.class)));
    }

    private static CompanyListItemResponse toItem(ResultSet rs) throws SQLException {
        return new CompanyListItemResponse(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("business_registration_no"),
                rs.getString("first_admin_name"),
                rs.getString("first_admin_email"),
                rs.getString("invitation_status"),
                rs.getString("signup_status"),
                rs.getString("company_code"),
                UtcTimes.toInstant(rs.getObject("created_at", LocalDateTime.class)));
    }
}
