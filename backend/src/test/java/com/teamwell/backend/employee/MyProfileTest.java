package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 임직원 본인의 명부 정보(API-EMP-015) 테스트. local 시드 명부(모두 가짜 값)를 읽는다. MySQL이 필요하다.
 */
class MyProfileTest extends FollowUpTestBase {

    private static final String PROFILE = "/api/v1/employees/me/profile";

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("UT-BE-EMP-085 본인 명부 7개 항목만 주고 내 정보와 겹치는 값과 비밀번호 해시·Google 식별값은 주지 않는다")
    void givesOwnProfile() {
        MvcTestResult result = get(PROFILE, login(EMPLOYEE1_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK).bodyJson().isStrictlyEqualTo("""
                {"data": {
                  "employeeNo": "TEST-0003",
                  "workEmail": "employee1@teamwell.test",
                  "birthDate": "1995-01-03",
                  "gender": "FEMALE",
                  "department": "개발팀",
                  "jobTitle": "사원",
                  "joinedOn": "2023-01-03"
                }}
                """);
    }

    @Test
    @DisplayName("UT-BE-EMP-086 비어 있는 명부 항목은 null로 준다")
    void allowsEmptyFields() {
        String token = login(EMPLOYEE1_EMAIL);
        jdbc.update("UPDATE employees SET work_email = NULL, birth_date = NULL, gender = NULL, department = NULL, "
                + "job_title = NULL, joined_on = NULL WHERE id = ?", employee1Id);
        entityManager.clear();

        MvcTestResult result = get(PROFILE, token);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = body(result).path("data");
        assertThat(data.path("employeeNo").asString()).isEqualTo("TEST-0003");
        for (String field : new String[] {"workEmail", "birthDate", "gender", "department", "jobTitle", "joinedOn"}) {
            assertThat(data.path(field).isNull()).as(field).isTrue();
        }
    }

    @Test
    @DisplayName("UT-BE-EMP-087 로그인 안 하면 401, 운영자이거나 소속이 끝나면 403")
    void rejectsWithoutAffiliation() {
        String token = login(EMPLOYEE1_EMAIL);
        assertError(mvc.get().uri(PROFILE).exchange(), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(get(PROFILE, login(OPERATOR_EMAIL)), HttpStatus.FORBIDDEN, "FORBIDDEN");

        endEmployee(employee1Id);
        entityManager.clear();
        assertError(get(PROFILE, token), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    private void assertError(MvcTestResult result, HttpStatus expected, String code) {
        assertThat(result).hasStatus(expected);
        assertThat(body(result).path("error").path("code").asString()).isEqualTo(code);
    }
}
