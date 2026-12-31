package com.teamwell.backend.examassignment;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

/** 인사 담당자가 확인할 수검 현황만 엑셀로 만든다. */
@Service
public class CorpExamAssignmentExcelService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final List<String> HEADERS = List.of("이름", "사번", "부서", "검진 상태", "완료일");

    public byte[] createWorkbook(List<CorpExamAssignmentListItemResponse> assignments) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("검진 현황");
            Row header = sheet.createRow(0);
            for (int column = 0; column < HEADERS.size(); column++) {
                header.createCell(column, CellType.STRING).setCellValue(HEADERS.get(column));
                sheet.setColumnWidth(column, 20 * 256);
            }
            for (int index = 0; index < assignments.size(); index++) {
                CorpExamAssignmentListItemResponse assignment = assignments.get(index);
                Row row = sheet.createRow(index + 1);
                row.createCell(0, CellType.STRING).setCellValue(assignment.employeeName());
                row.createCell(1, CellType.STRING).setCellValue(assignment.employeeNo());
                row.createCell(2, CellType.STRING).setCellValue(assignment.department());
                row.createCell(3, CellType.STRING).setCellValue(statusLabel(assignment.attendanceStatus()));
                row.createCell(4, CellType.STRING).setCellValue(
                        assignment.attendanceStatus() == AttendanceStatus.COMPLETED
                                && assignment.completedAt() != null
                                        ? assignment.completedAt().atZone(SEOUL).toLocalDate().toString() : "");
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "검진 현황 파일을 만들지 못했어요.");
        }
    }

    private String statusLabel(AttendanceStatus status) {
        return switch (status) {
            case NOT_EXAMINED -> "미수검";
            case PENDING_CONFIRMATION -> "확인 대기";
            case COMPLETED -> "수검 완료";
            case EXCLUDED -> "제외";
        };
    }
}
