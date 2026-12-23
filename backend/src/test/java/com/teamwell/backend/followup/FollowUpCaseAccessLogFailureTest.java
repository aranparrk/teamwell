package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.teamwell.backend.accesslog.HealthDataAccessLog;
import com.teamwell.backend.accesslog.HealthDataAccessLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 열람 기록을 저장하지 못하면 사후관리 상세 내용도 돌려주지 않는지 확인한다(HEALTH 명세 2.1, API-HEALTH-009 3.5).
 * 기록 저장소만 가짜로 바꾸므로 앱 전체 설정이 달라져 별도 클래스로 둔다.
 */
class FollowUpCaseAccessLogFailureTest extends FollowUpTestBase {

    @MockitoBean
    private HealthDataAccessLogRepository accessLogRepository;

    @Test
    @DisplayName("UT-BE-HEALTH-076 열람 기록 저장에 실패하면 500이고 상세 내용은 주지 않는다")
    void detailIsNotReturnedWhenAccessLogFails() {
        long caseId = insertApprovedCase(employee1Assignment, employee1Id, employee1AccountId, "IN_PROGRESS");
        when(accessLogRepository.saveAndFlush(any(HealthDataAccessLog.class)))
                .thenThrow(new IllegalStateException("저장 실패(테스트)"));

        MvcTestResult result = get("/api/v1/follow-up-cases/" + caseId);

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        String content = new String(result.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(content).contains("INTERNAL_ERROR").doesNotContain("테스트직원일").doesNotContain("지정 사유");
    }
}
