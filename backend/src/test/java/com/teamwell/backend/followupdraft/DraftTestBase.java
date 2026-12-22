package com.teamwell.backend.followupdraft;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.teamwell.backend.followup.FollowUpTestBase;

/**
 * 안내 초안(API-HEALTH-011~014)·안내 발송(API-HEALTH-015) 테스트가 함께 쓰는 바탕. 가짜 AI와 가짜 발송기를 끼워 넣는다.
 * 모든 값은 명백한 가짜다(COM-08).
 */
@Import(DraftTestConfig.class)
public abstract class DraftTestBase extends FollowUpTestBase {

    @Autowired
    protected FakeDraftGenerator fakeAi;

    @Autowired
    protected FakeNotificationDispatcher fakeDispatcher;

    @Autowired
    private EntityManager entityManager;

    /** 테스트는 롤백되는 한 트랜잭션 안에서 도니, JDBC로 읽기 전에 JPA 변경을 DB로 내보낸다. */
    protected void flush() {
        entityManager.flush();
    }

    @BeforeEach
    protected void resetFakes() {
        fakeAi.reset();
        fakeDispatcher.reset();
    }

    protected MvcTestResult patch(String uri, String json) {
        return mvc.patch().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + healthToken)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    protected String errorCode(MvcTestResult result) {
        return body(result).path("error").path("code").asString();
    }

    /** employee1의 승인된 결과지를 근거로 한 사후관리 건. 판정은 일반질환 의심이다. */
    protected long openCase(String status) {
        return insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, status);
    }

    /**
     * 초안 한 개. editedBody가 null이면 고치지 않은 것이고, reviewed가 true면 검토 완료(검토자는 보건 담당자)다.
     * AI 원본에는 이름 자리표시를 넣어 둔다.
     */
    protected long insertDraft(long caseId, String editedBody, boolean reviewed) {
        jdbc.update("INSERT INTO follow_up_drafts (follow_up_case_id, ai_summary, generated_body, edited_body, "
                + "source_references, reviewed_by_account_id, reviewed_at) "
                + "VALUES (?, '요약(가짜)', '안녕하세요 {employeeName}님, 원본(가짜)', ?, '[{\"title\":\"가짜 지침\"}]', ?, "
                + (reviewed ? "UTC_TIMESTAMP()" : "NULL") + ")",
                caseId, editedBody, reviewed ? healthAccountId : null);
        return lastInsertId();
    }

    /** 발송에 실패한 기록만 있는 안내. */
    protected long insertFailedGuidance(long caseId, long draftId) {
        jdbc.update("INSERT INTO notifications (follow_up_case_id, follow_up_draft_id, created_by_account_id, "
                + "notification_type, title, body) VALUES (?, ?, ?, 'FOLLOW_UP_GUIDANCE', '안내(가짜)', '본문(가짜)')",
                caseId, draftId, healthAccountId);
        long notificationId = lastInsertId();
        jdbc.update("INSERT INTO notification_deliveries (notification_id, delivery_status, failure_reason) "
                + "VALUES (?, 'FAILED', '실패(가짜)')", notificationId);
        return notificationId;
    }

    /** 보건 담당자에게 보이면 안 되는 건과 그 초안: 다른 기업 직원의 건, 퇴사한 직원의 건. */
    protected record HiddenCases(long otherCase, long endedCase, long otherDraft, long endedDraft) {

        /** 건 ID 둘과 없는 ID. */
        public long[] caseIds() {
            return new long[] {otherCase, endedCase, 999_999_999L};
        }

        /** 초안 ID 둘과 없는 ID. */
        public long[] draftIds() {
            return new long[] {otherDraft, endedDraft, 999_999_999L};
        }
    }

    protected HiddenCases insertHiddenCases() {
        long otherAssignment = insertOtherCompanyAssignment();
        long otherEmployee = jdbc.queryForObject("SELECT employee_id FROM exam_assignments WHERE id = ?",
                Long.class, otherAssignment);
        long otherCase = insertApprovedCase(otherAssignment, otherEmployee, employee1AccountId, "IN_PROGRESS");
        long endedCase = insertApprovedCase(employee2Assignment, employee2Id, employee2AccountId, "IN_PROGRESS");
        long otherDraft = insertDraft(otherCase, null, true);
        long endedDraft = insertDraft(endedCase, null, true);
        endEmployee(employee2Id);
        return new HiddenCases(otherCase, endedCase, otherDraft, endedDraft);
    }

    protected int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    protected int draftCount(long caseId) {
        return count("SELECT COUNT(*) FROM follow_up_drafts WHERE follow_up_case_id = ?", caseId);
    }
}
