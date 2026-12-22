package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 기업코드·사번 소속 확인(API-AUTH-009) 테스트. local 시드 기업에 계정 없는 가짜 임직원을 넣고 확인한다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다. 클래스 전체 @Transactional로 넣은 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AffiliationVerifyTest {

    private static final String VERIFY_PATH = "/api/v1/auth/affiliations/verify";
    private static final String COMPANY_CODE = "TW-0000-TEST";
    private static final String NEW_EMPLOYEE_NO = "UT-0001";
    private static final String NEW_EMPLOYEE_PHONE = "01000009876";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("UT-BE-AUTH-033 맞는 기업코드와 사번이면 명부 휴대전화 끝 4자리와 소속 확인 증표를 준다")
    void verifiesActiveEmployee() throws Exception {
        insertEmployeeWithoutAccount();

        MvcTestResult result = verify(COMPANY_CODE, NEW_EMPLOYEE_NO);

        assertThat(result).hasStatus(HttpStatus.OK);
        String body = result.getResponse().getContentAsString();
        JsonNode data = objectMapper.readTree(body).path("data");
        assertThat(data.path("affiliationToken").asString()).isNotBlank();
        assertThat(data.path("expiresAt").asString()).isNotBlank();
        assertThat(data.path("phoneLast4").asString()).isEqualTo("9876");
        assertThat(body).doesNotContain(NEW_EMPLOYEE_PHONE);
    }

    @Test
    @DisplayName("UT-BE-AUTH-034 없는 기업코드면 404다")
    void unknownCompanyCodeIsNotFound() {
        insertEmployeeWithoutAccount();

        assertNotFound(verify("TW-9999-NONE", NEW_EMPLOYEE_NO));
    }

    @Test
    @DisplayName("UT-BE-AUTH-035 그 기업에 없는 사번이면 034와 같은 404다")
    void unknownEmployeeNoIsNotFound() {
        assertNotFound(verify(COMPANY_CODE, "UT-9999"));
    }

    @Test
    @DisplayName("UT-BE-AUTH-036 퇴사한 임직원의 사번이면 034와 같은 404다")
    void endedEmployeeIsNotFound() {
        insertEmployeeWithoutAccount();
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE employee_no = ?", NEW_EMPLOYEE_NO);

        assertNotFound(verify(COMPANY_CODE, NEW_EMPLOYEE_NO));
    }

    @Test
    @DisplayName("UT-BE-AUTH-037 이미 가입한 임직원의 사번이면 034와 같은 404이고 가입 여부를 알리지 않는다")
    void alreadyRegisteredEmployeeIsNotFound() {
        assertNotFound(verify(COMPANY_CODE, "TEST-0003"));
    }

    @Test
    @DisplayName("UT-BE-AUTH-038 명부 필수 정보가 비어 있는 임직원이면 034와 같은 404다")
    void incompleteEmployeeIsNotFound() {
        insertEmployeeWithoutAccount();
        jdbcTemplate.update("UPDATE employees SET phone_number = NULL WHERE employee_no = ?", NEW_EMPLOYEE_NO);

        assertNotFound(verify(COMPANY_CODE, NEW_EMPLOYEE_NO));
    }

    @Test
    @DisplayName("UT-BE-AUTH-039 기업코드나 사번이 비면 400이다")
    void blankInputIsValidationFailed() throws Exception {
        MvcTestResult result = verify("", " ");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "VALIDATION_FAILED"}}
                """);
        assertThat(result.getResponse().getContentAsString()).contains("companyCode", "employeeNo");
    }

    @Test
    @DisplayName("UT-BE-AUTH-043 소속 확인 주소에서 20번 틀린 IP는 맞게 입력해도 429다")
    void tooManyFailuresAreRateLimited() {
        insertEmployeeWithoutAccount();
        // 다른 테스트의 횟수와 섞이지 않게 이 테스트만 쓰는 가짜 IP로 보낸다.
        String ip = "192.0.2.43";
        for (int i = 0; i < 20; i++) {
            assertNotFound(verify(COMPANY_CODE, "UT-9999", ip));
        }

        assertThat(verify(COMPANY_CODE, NEW_EMPLOYEE_NO, ip))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "RATE_LIMITED"}}
                """);
    }

    private void insertEmployeeWithoutAccount() {
        jdbcTemplate.update("""
                INSERT INTO employees (company_id, employee_no, name, phone_number, work_email, birth_date, gender,
                                       department, job_title, joined_on)
                SELECT id, ?, '테스트신규', ?, 'new-employee@teamwell.test', '1995-01-05', 'FEMALE',
                       '개발팀', '사원', '2024-01-05'
                FROM companies WHERE company_code = ?
                """, NEW_EMPLOYEE_NO, NEW_EMPLOYEE_PHONE, COMPANY_CODE);
    }

    private void assertNotFound(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "RESOURCE_NOT_FOUND", "message": "기업코드 또는 사번을 확인해 주세요."}}
                """);
    }

    private MvcTestResult verify(String companyCode, String employeeNo) {
        return verify(companyCode, employeeNo, "127.0.0.1");
    }

    private MvcTestResult verify(String companyCode, String employeeNo, String ip) {
        return mvc.post().uri(VERIFY_PATH)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AffiliationVerifyRequest(companyCode, employeeNo)))
                .exchange();
    }
}
