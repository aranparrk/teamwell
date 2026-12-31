package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

class EmployeeExcelUploadTest extends FollowUpTestBase {

    private static final String EXCEL_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private final List<String> createdEmployeeNos = new ArrayList<>();

    @AfterEach
    void cleanUpExcelEmployees() {
        for (String employeeNo : createdEmployeeNos) {
            jdbc.update("DELETE FROM exam_assignments WHERE employee_id IN "
                    + "(SELECT id FROM employees WHERE employee_no = ?)", employeeNo);
            jdbc.update("DELETE FROM employees WHERE employee_no = ?", employeeNo);
        }
        createdEmployeeNos.clear();
    }

    @Test
    @DisplayName("UT-BE-CORP-103 임직원 등록 엑셀 양식을 내려받는다")
    void downloadsTemplate() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/v1/employees/template")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(HR_EMAIL))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getContentType()).contains(EXCEL_CONTENT_TYPE);
        try (XSSFWorkbook workbook = new XSSFWorkbook(
                new java.io.ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            Row header = workbook.getSheetAt(0).getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("이름");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("사번");
            assertThat(header.getCell(5).getStringCellValue()).isEqualTo("부서");
            assertThat(header.getCell(6).getStringCellValue()).isEqualTo("직급");
            assertThat(header.getCell(8).getStringCellValue()).isEqualTo("전화번호");
        }
    }

    @Test
    @DisplayName("UT-BE-CORP-104 오류 행을 제외하고 정상 행만 등록하며 중도 입사자 검진 대상을 만든다")
    void validatesRowsAndRegistersOnlyValidEmployees() throws Exception {
        String validEmployeeNo = uniqueEmployeeNo("VALID");
        String secondValidEmployeeNo = uniqueEmployeeNo("VALID-FEMALE");
        String duplicateEmployeeNo = uniqueEmployeeNo("DUP");
        createdEmployeeNos.add(validEmployeeNo);
        createdEmployeeNos.add(secondValidEmployeeNo);
        String existingEmployeeNumber = jdbc.queryForObject("SELECT employee_no FROM employees WHERE id = ?",
                String.class, employee1Id);
        LocalDate midYearJoinedOn = LocalDate.of(year, 6, 1);
        if (midYearJoinedOn.isAfter(LocalDate.now(ZoneId.of("Asia/Seoul")))) {
            midYearJoinedOn = midYearJoinedOn.minusYears(1);
        }
        byte[] workbook = workbook(List.of(
                row("정상 직원", validEmployeeNo, "1990-01-15", "남", "valid-excel@teamwell.test",
                        "인사팀", "대리", midYearJoinedOn.toString(), "010-1234-5678"),
                row("정상 직원 2", secondValidEmployeeNo, "1991-02-15", "여", "valid-female@teamwell.test",
                        "개발팀", "과장", midYearJoinedOn.toString(), "010-2345-6789"),
                row("이메일 오류", uniqueEmployeeNo("EMAIL"), "1991-02-15", "남", "bad-email",
                        "인사팀", "대리", "2026-06-01", "010-2345-6789"),
                row("기존 사번", existingEmployeeNumber, "1992-03-15", "남", "existing@teamwell.test",
                        "인사팀", "대리", "2026-06-01", "010-3456-7890"),
                row("중복 사번 1", duplicateEmployeeNo, "1993-04-15", "남", "dup1@teamwell.test",
                        "인사팀", "대리", "2026-06-01", "010-4567-8901"),
                row("중복 사번 2", duplicateEmployeeNo, "1994-05-15", "여", "dup2@teamwell.test",
                        "개발팀", "과장", "2026-06-01", "010-5678-9012")));
        MockMultipartFile file = excelFile(workbook);
        String token = login(HR_EMAIL);

        MvcTestResult validationResult = upload("/api/v1/employees/bulk/validation", file, token);
        assertThat(validationResult).hasStatus(HttpStatus.OK);
        JsonNode validation = body(validationResult).path("data");
        assertThat(validation.path("totalCount").intValue()).isEqualTo(6);
        assertThat(validation.path("validCount").intValue()).isEqualTo(2);
        assertThat(validation.path("invalidCount").intValue()).isEqualTo(4);
        assertThat(validation.path("errors").toString()).contains("workEmail", "DUPLICATE_EMPLOYEE_NO");
        assertThat(validation.path("errors").get(0).has("rowNumber")).isTrue();
        assertThat(validation.path("errors").get(0).has("field")).isTrue();
        assertThat(validation.path("errors").get(0).has("code")).isTrue();
        assertThat(validation.path("errors").get(0).has("message")).isTrue();

        MvcTestResult registrationResult = upload("/api/v1/employees/bulk", file, token);
        assertThat(registrationResult).hasStatus(HttpStatus.CREATED);
        JsonNode registration = body(registrationResult).path("data");
        assertThat(registration.path("totalCount").intValue()).isEqualTo(6);
        assertThat(registration.path("successCount").intValue()).isEqualTo(2);
        assertThat(registration.path("failureCount").intValue()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE employee_no = ?", Integer.class,
                validEmployeeNo)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT department FROM employees WHERE employee_no = ?", String.class,
                validEmployeeNo)).isEqualTo("인사팀");
        assertThat(jdbc.queryForObject("SELECT job_title FROM employees WHERE employee_no = ?", String.class,
                validEmployeeNo)).isEqualTo("대리");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.employee_no = ? AND a.exam_type = 'REGULAR' "
                + "AND a.round_no = 1 AND a.due_on IS NULL", Integer.class, validEmployeeNo)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.employee_no = ? AND a.exam_type = 'REGULAR' "
                + "AND a.round_no = 1 AND a.due_on IS NULL", Integer.class, secondValidEmployeeNo)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-056 모든 행이 오류면 200과 successCount 0을 반환한다")
    void returnsOkWhenEveryRegistrationRowIsInvalid() throws Exception {
        byte[] workbook = workbook(List.<String[]>of(
                row("오류 직원", uniqueEmployeeNo("ALL-INVALID"), "1990-01-15", "남", "bad-email",
                        "인사팀", "대리", "2020-01-01", "010-1234-5678")));

        MvcTestResult result = upload("/api/v1/employees/bulk", excelFile(workbook), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode response = body(result).path("data");
        assertThat(response.path("totalCount").intValue()).isEqualTo(1);
        assertThat(response.path("successCount").intValue()).isZero();
        assertThat(response.path("failureCount").intValue()).isEqualTo(1);
        assertThat(response.path("errors").get(0).path("field").asString()).isEqualTo("workEmail");
    }

    @Test
    @DisplayName("UT-BE-CORP-106 부서나 직급이 비어 있는 행은 오류로 분류한다")
    void rejectsRowsWithoutDepartmentOrJobTitle() throws Exception {
        byte[] workbook = workbook(List.of(
                row("부서 누락", uniqueEmployeeNo("NO-DEPARTMENT"), "1990-01-15", "남", "dept@teamwell.test",
                        "", "대리", "2020-01-01", "010-1234-5678"),
                row("직급 누락", uniqueEmployeeNo("NO-JOB-TITLE"), "1990-01-15", "여", "title@teamwell.test",
                        "인사팀", "", "2020-01-01", "010-2345-6789")));

        MvcTestResult result = upload("/api/v1/employees/bulk/validation", excelFile(workbook), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode response = body(result).path("data");
        assertThat(response.path("validCount").intValue()).isZero();
        assertThat(response.path("invalidCount").intValue()).isEqualTo(2);
        JsonNode errors = response.path("errors");
        assertThat(errors.size()).isEqualTo(2);
        assertThat(errors.get(0).path("rowNumber").intValue()).isEqualTo(2);
        assertThat(errors.get(0).path("field").asString()).isEqualTo("department");
        assertThat(errors.get(0).path("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(errors.get(1).path("rowNumber").intValue()).isEqualTo(3);
        assertThat(errors.get(1).path("field").asString()).isEqualTo("jobTitle");
    }

    @Test
    @DisplayName("UT-BE-CORP-107 점으로 구분한 날짜와 슬래시 날짜의 존재하지 않는 날짜를 오류로 분류한다")
    void rejectsImpossibleDatesInSupportedFormats() throws Exception {
        byte[] workbook = workbook(List.of(
                row("점 날짜 오류", uniqueEmployeeNo("DOT-DATE"), "1990.02.31", "남", "dot@teamwell.test",
                        "인사팀", "대리", "2020-01-01", "010-1234-5678"),
                row("슬래시 날짜 오류", uniqueEmployeeNo("SLASH-DATE"), "1990/02/31", "여",
                        "slash@teamwell.test", "개발팀", "과장", "2020-01-01", "010-2345-6789")));

        MvcTestResult result = upload("/api/v1/employees/bulk/validation", excelFile(workbook), login(HR_EMAIL));

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode response = body(result).path("data");
        assertThat(response.path("validCount").intValue()).isZero();
        assertThat(response.path("invalidCount").intValue()).isEqualTo(2);
        assertThat(response.path("errors").toString()).contains("birthDate", "VALIDATION_FAILED");
    }

    @Test
    @DisplayName("UT-BE-CORP-105 기업 인사 담당자가 아니면 엑셀 명단을 검증하거나 등록할 수 없다")
    void restrictsExcelEndpointsToCompanyAdmins() throws Exception {
        MockMultipartFile file = excelFile(workbook(List.of()));
        String employeeToken = login(EMPLOYEE1_EMAIL);

        assertThat(mvc.get().uri("/api/v1/employees/template")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + employeeToken)
                .exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(upload("/api/v1/employees/bulk/validation", file, employeeToken))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(upload("/api/v1/employees/bulk", file, employeeToken))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    private MvcTestResult upload(String uri, MockMultipartFile file, String token) {
        return mvc.post().uri(uri).multipart().file(file)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();
    }

    private MockMultipartFile excelFile(byte[] bytes) {
        return new MockMultipartFile("file", "employees.xlsx", EXCEL_CONTENT_TYPE, bytes);
    }

    private byte[] workbook(List<String[]> rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("임직원 명단");
            Row header = sheet.createRow(0);
            List<String> headers = List.of("이름", "사번", "생년월일", "성별", "사내메일", "부서", "직급", "입사년월일",
                    "전화번호");
            for (int column = 0; column < headers.size(); column++) {
                header.createCell(column).setCellValue(headers.get(column));
            }
            for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
                Row row = sheet.createRow(rowIndex + 1);
                String[] values = rows.get(rowIndex);
                for (int column = 0; column < values.length; column++) {
                    row.createCell(column).setCellValue(values[column]);
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private String[] row(String name, String employeeNo, String birthDate, String gender, String workEmail,
            String department, String jobTitle, String joinedOn, String phoneNumber) {
        return new String[] {name, employeeNo, birthDate, gender, workEmail, department, jobTitle, joinedOn,
                phoneNumber};
    }

    private String uniqueEmployeeNo(String label) {
        return "EX91-" + label + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
    }
}
