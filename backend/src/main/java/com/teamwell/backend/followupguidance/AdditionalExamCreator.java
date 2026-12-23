package com.teamwell.backend.followupguidance;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.teamwell.backend.followup.FollowUpCase;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;

/**
 * 안내 첫 발송에 성공했을 때 추가검진 건과 직원 체크리스트를 만든다(API-HEALTH-015).
 * 반드시 안내 발송 트랜잭션 안에서 불러야 한다. 그래야 중간에 실패하면 함께 되돌려진다.
 */
@Component
public class AdditionalExamCreator {

    /** 직원 체크리스트의 고정 3개 항목(순서대로). 보건 담당자가 만들거나 고치지 않는다. */
    static final List<String> CHECKLIST_ITEMS = List.of("병원 예약하기", "확진검사 받기", "결과지 제출하기");

    /** 만든 추가검진. */
    public record Created(Long assignmentId, int roundNo, LocalDate dueOn) {
    }

    private final JdbcClient jdbc;

    public AdditionalExamCreator(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 같은 직원·같은 검진 연도의 다음 차수 추가검진을 만들고, 체크리스트 3개를 붙인다.
     *
     * @param sentAt 안내를 보낸 시각. 제출 기한 계산의 기준이다.
     */
    public Created create(FollowUpCase followUpCase, Instant sentAt) {
        Long employeeId = followUpCase.getEmployee().getId();
        Short examYear = followUpCase.getExamAssignment().getExamYear();

        int roundNo = jdbc.sql("""
                SELECT COALESCE(MAX(round_no), 0) + 1 FROM exam_assignments
                WHERE employee_id = :employeeId AND exam_year = :examYear AND exam_type = 'ADDITIONAL'
                """)
                .param("employeeId", employeeId).param("examYear", examYear)
                .query(Integer.class).single();
        LocalDate dueOn = AdditionalExamDueDate.fromSentAt(sentAt, holidaysAround(sentAt));

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, source_follow_up_case_id,
                                              due_on)
                VALUES (:employeeId, :examYear, 'ADDITIONAL', :roundNo, :caseId, :dueOn)
                """)
                .param("employeeId", employeeId).param("examYear", examYear).param("roundNo", roundNo)
                .param("caseId", followUpCase.getId()).param("dueOn", dueOn)
                .update(keyHolder);
        Long assignmentId = keyHolder.getKey().longValue();

        for (int i = 0; i < CHECKLIST_ITEMS.size(); i++) {
            jdbc.sql("""
                    INSERT INTO follow_up_checklist_items (follow_up_case_id, sort_order, item_text)
                    VALUES (:caseId, :sortOrder, :itemText)
                    """)
                    .param("caseId", followUpCase.getId()).param("sortOrder", i + 1)
                    .param("itemText", CHECKLIST_ITEMS.get(i))
                    .update();
        }
        return new Created(assignmentId, roundNo, dueOn);
    }

    /**
     * 30일째 날 뒤 한 달 안의 공휴일. 연휴가 길어도 이 범위 안에서 다음 평일이 나온다.
     * holidays 표를 채우는 기능이 아직 없으면 빈 집합이라 주말만 건너뛴다.
     */
    private Set<LocalDate> holidaysAround(Instant sentAt) {
        LocalDate from = AdditionalExamDueDate.firstCandidate(sentAt);
        return new HashSet<>(jdbc.sql("SELECT holiday_on FROM holidays WHERE holiday_on BETWEEN :from AND :to")
                .param("from", from).param("to", from.plusDays(30))
                .query(LocalDate.class).list());
    }
}
