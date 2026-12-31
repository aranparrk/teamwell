package com.teamwell.backend.examassignment;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamType;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CorpExamAssignmentExcelServiceTest {

    private final CorpExamAssignmentExcelService service = new CorpExamAssignmentExcelService();

    @Test
    @DisplayName("UT-BE-CORP-117 신고 검진일이 없어도 완료 시각의 서울 날짜를 엑셀에 기록한다")
    void exportsOnlyAllowedExamStatusFields() throws Exception {
        CorpExamAssignmentListItemResponse assignment = new CorpExamAssignmentListItemResponse(
                71L, 5L, "E0001", "홍길동", "인사팀", "대리", (short) 2027, ExamType.REGULAR,
                AttendanceStatus.COMPLETED, null, Instant.parse("2027-12-30T15:30:00Z"), true,
                CorpExamReviewStatus.APPROVED, LocalDate.of(2027, 12, 31));

        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(service.createWorkbook(List.of(assignment))))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 5);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("이름");
            assertThat(sheet.getRow(0).getCell(4).getStringCellValue()).isEqualTo("완료일");
            assertThat(sheet.getRow(1).getCell(3).getStringCellValue()).isEqualTo("수검 완료");
            assertThat(sheet.getRow(1).getCell(4).getStringCellValue()).isEqualTo("2027-12-31");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).doesNotContain("판정", "수치", "PDF");
        }
    }
}
