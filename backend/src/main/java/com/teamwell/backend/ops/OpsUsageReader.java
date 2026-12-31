package com.teamwell.backend.ops;

import java.time.LocalDateTime;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 서비스 전체의 누적 가입자 수를 센다(API-OPS-002). 운영자와 비활성 계정은 뺀다. 모든 시각은 DB의 UTC 값이다.
 */
@Component
public class OpsUsageReader {

    private final JdbcClient jdbc;

    public OpsUsageReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 지금 소속이 있는 가입자 수. */
    public long countCurrent(LocalDateTime now) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM accounts a
                WHERE a.role <> 'OPERATOR'
                  AND a.employee_id IS NOT NULL
                  AND (a.disabled_at IS NULL OR a.disabled_at > :now)
                """)
                .param("now", now)
                .query(Long.class).single();
    }

    /**
     * 이미 지난 달의 말일 기준 가입자 수. 그전에 소속이 해제된 계정은 뺀다.
     * 재소속한 시각은 DB에 없어서, 재소속한 계정도 지난 달에는 해제된 것으로 센다(명세에 적힌 근사치).
     *
     * @param nextMonthStart 다음 달이 시작하는 시각(UTC). 이 시각은 포함하지 않는다
     */
    public long countAtMonthEnd(LocalDateTime nextMonthStart) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM accounts a
                WHERE a.role <> 'OPERATOR'
                  AND a.created_at < :nextMonthStart
                  AND (a.disabled_at IS NULL OR a.disabled_at >= :nextMonthStart)
                  AND NOT EXISTS (
                    SELECT 1 FROM employee_affiliation_history h
                    WHERE h.account_id = a.id AND h.ended_at < :nextMonthStart)
                """)
                .param("nextMonthStart", nextMonthStart)
                .query(Long.class).single();
    }
}
