package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.followup.FollowUpTestBase;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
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
    @DisplayName("UT-BE-CORP-103 임직원 등록용 엑셀 양식을 내려받는다")
    void downloadsTemplate() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/v1/employees/excel/template")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + login(HR_EMAIL))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getContentType()).contains(EXCEL_CONTENT_TYPE);
        try (XSSFWorkbook workbook = new XSSFWorkbook(
                new java.io.ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            Row header = workbook.getSheetAt(0).getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("이름");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("사번");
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
        if (midYearJoinedOn.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Seoul")))) {
            midYearJoinedOn = midYearJoinedOn.minusYears(1);
        }
        byte[] workbook = workbook(List.of(
                new String[] {"정상 직원", validEmployeeNo, "1990-01-15", "남", "valid-excel@teamwell.test", "", "",
                        midYearJoinedOn.toString(), "010-1234-5678"},
                new String[] {"정상 직원 2", secondValidEmployeeNo, "1991-02-15", "여",
                        "valid-female@teamwell.test", "", "", midYearJoinedOn.toString(), "010-2345-6789"},
                new String[] {"이메일 오류", uniqueEmployeeNo("EMAIL"), "1991-02-15", "여", "bad-email", "", "",
                        "2026-06-01", "010-2345-6789"},
                new String[] {"기존 사번", existingEmployeeNumber, "1992-03-15", "여", "existing@teamwell.test", "", "",
                        "2026-06-01", "010-3456-7890"},
                new String[] {"중복 사번 1", duplicateEmployeeNo, "1993-04-15", "남", "dup1@teamwell.test", "", "",
                        "2026-06-01", "010-4567-8901"},
                new String[] {"중복 사번 2", duplicateEmployeeNo, "1994-05-15", "여", "dup2@teamwell.test", "", "",
                        "2026-06-01", "010-5678-9012"}));
        MockMultipartFile file = excelFile(workbook);
        String token = login(HR_EMAIL);

        MvcTestResult validationResult = upload("/api/v1/employees/excel/validate", file, token);
        assertThat(validationResult).hasStatus(HttpStatus.OK);
        JsonNode validation = body(validationResult).path("data");
        assertThat(validation.path("totalRows").intValue()).isEqualTo(6);
        assertThat(validation.path("validCount").intValue()).isEqualTo(2);
        assertThat(validation.path("errorCount").intValue()).isEqualTo(4);
        assertThat(validation.path("validRows").get(0).path("gender").asString()).isEqualTo("MALE");
        assertThat(validation.path("validRows").get(1).path("gender").asString()).isEqualTo("FEMALE");
        assertThat(validation.path("validRows").get(0).path("department").isNull()).isTrue();
        assertThat(validation.path("errorRows").get(0).path("rowNumber").intValue()).isEqualTo(4);
        assertThat(validation.path("errorRows").get(0).path("errors").get(0).path("field").asString())
                .isEqualTo("workEmail");
        assertThat(validation.path("errorRows").get(0).path("errors").get(0).path("reason").asString())
                .contains("이메일 형식");
        assertThat(validation.path("errorRows").toString())
                .contains("rowNumber", "workEmail", "employeeNo", "중복");

        MvcTestResult registrationResult = upload("/api/v1/employees/excel", file, token);
        assertThat(registrationResult).hasStatus(HttpStatus.CREATED);
        JsonNode registration = body(registrationResult).path("data");
        assertThat(registration.path("registeredCount").intValue()).isEqualTo(2);
        assertThat(registration.path("errorCount").intValue()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE employee_no = ?", Integer.class,
                validEmployeeNo)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.employee_no = ? AND a.exam_type = 'REGULAR' "
                + "AND a.round_no = 1 AND a.due_on IS NULL", Integer.class, validEmployeeNo)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM exam_assignments a JOIN employees e "
                + "ON e.id = a.employee_id WHERE e.employee_no = ? AND a.exam_type = 'REGULAR' "
                + "AND a.round_no = 1 AND a.due_on IS NULL", Integer.class, secondValidEmployeeNo)).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-CORP-105 기업 인사 담당자가 아니면 엑셀 명단을 검증하거나 등록할 수 없다")
    void restrictsExcelEndpointsToCompanyAdmins() throws Exception {
        MockMultipartFile file = excelFile(workbook(List.of()));
        String employeeToken = login(EMPLOYEE1_EMAIL);

        assertThat(mvc.get().uri("/api/v1/employees/excel/template")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + employeeToken)
                .exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(upload("/api/v1/employees/excel/validate", file, employeeToken))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(upload("/api/v1/employees/excel", file, employeeToken))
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

    private String uniqueEmployeeNo(String label) {
        return "EX91-" + label + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
    }
}
