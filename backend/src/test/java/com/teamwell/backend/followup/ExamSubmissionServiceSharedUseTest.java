package com.teamwell.backend.followup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.examsubmission.ExamSubmission;
import com.teamwell.backend.examsubmission.ExamSubmissionRepository;
import com.teamwell.backend.examsubmission.ExamSubmissionService;
import com.teamwell.backend.examsubmission.JudgmentCode;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/**
 * #117에서 다른 패키지(대시보드·사후관리)가 쓰도록 공개한 ExamSubmissionService의 viewer()·needsCheck()가
 * 공개 전과 같게 동작하는지, 그리고 새 주소의 역할 검사(SecurityConfig)를 확인한다. MySQL이 필요하다.
 */
class ExamSubmissionServiceSharedUseTest extends FollowUpTestBase {

    @Autowired
    private ExamSubmissionService examSubmissionService;

    @Autowired
    private ExamSubmissionRepository submissionRepository;

    @Autowired
    private EntityManager entityManager;

    private AuthenticatedAccount principal(long accountId, AccountRole role) {
        return new AuthenticatedAccount(accountId, null, role);
    }

    private boolean needsCheck(String extractionStatus, String examinedOn, JudgmentCode... judgments) {
        long id = insertSubmission(employee1Assignment, employee1AccountId, "2026-12-01 01:00:00",
                extractionStatus, examinedOn);
        ExamSubmission submission = submissionRepository.findById(id).orElseThrow();
        return examSubmissionService.needsCheck(submission, List.of(judgments));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-077 viewer()는 재직 중인 보건 담당자의 계정·직원·기업 ID를 주고 그 밖에는 403 FORBIDDEN이다")
    void viewerBehavesAsBefore() {
        ExamSubmissionService.Viewer viewer = examSubmissionService
                .viewer(principal(healthAccountId, AccountRole.HEALTH_MANAGER));

        assertThat(viewer.accountId()).isEqualTo(healthAccountId);
        assertThat(viewer.employeeId()).isEqualTo(healthEmployeeId);
        assertThat(viewer.companyId()).isEqualTo(companyId());

        assertThatThrownBy(() -> examSubmissionService.viewer(principal(employee1AccountId, AccountRole.EMPLOYEE)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        endEmployee(healthEmployeeId);
        entityManager.clear();   // JDBC로 바꾼 값을 JPA가 다시 읽게 한다
        assertThatThrownBy(() -> examSubmissionService
                .viewer(principal(healthAccountId, AccountRole.HEALTH_MANAGER)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    @DisplayName("UT-BE-HEALTH-078 needsCheck()는 추출 실패·검진일 없음·판정 없음이면 true이고 추출 중이거나 모두 읽었으면 false다")
    void needsCheckBehavesAsBefore() {
        assertThat(needsCheck("FAILED", "2026-11-20", JudgmentCode.NORMAL_A)).isTrue();
        assertThat(needsCheck("SUCCEEDED", null, JudgmentCode.NORMAL_A)).isTrue();
        assertThat(needsCheck("SUCCEEDED", "2026-11-20")).isTrue();
        assertThat(needsCheck("PENDING", null)).isFalse();      // 아직 추출 중이면 빈 값이 당연하다
        assertThat(needsCheck("PROCESSING", null)).isFalse();
        assertThat(needsCheck("SUCCEEDED", "2026-11-20", JudgmentCode.NORMAL_A)).isFalse();
    }

    @Test
    @DisplayName("UT-BE-HEALTH-079 대시보드·후보·사후관리 주소는 보건 담당자만 열 수 있다")
    void newAddressesAreHealthManagerOnly() {
        String[] addresses = {"/api/v1/dashboards/health", "/api/v1/follow-up-candidates",
                "/api/v1/follow-up-cases", "/api/v1/follow-up-cases/999999999"};
        String employeeToken = login(EMPLOYEE1_EMAIL);
        String hrToken = login(HR_EMAIL);
        String operatorToken = login(OPERATOR_EMAIL);

        for (String address : addresses) {
            assertThat(mvc.get().uri(address).exchange()).as(address + " 로그인 없음").hasStatus(HttpStatus.UNAUTHORIZED);
            for (String token : new String[] {employeeToken, hrToken, operatorToken}) {
                assertThat(get(address, token)).as(address + " 보건 담당자 아님").hasStatus(HttpStatus.FORBIDDEN);
            }
            assertThat(get(address).getResponse().getStatus()).as(address + " 보건 담당자")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value());
        }
        assertThat(post("/api/v1/follow-up-cases", "{}")).hasStatus(HttpStatus.BAD_REQUEST);   // 보건 담당자는 통과해 입력 검사에서 막힌다
        assertThat(mvc.post().uri("/api/v1/follow-up-cases")
                .header("Authorization", "Bearer " + employeeToken)
                .contentType("application/json").content("{}").exchange()).hasStatus(HttpStatus.FORBIDDEN);
    }
}
