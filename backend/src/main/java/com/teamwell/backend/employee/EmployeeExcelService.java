package com.teamwell.backend.employee;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** CORP-01 엑셀 양식, 검증, 임직원 일괄 등록을 처리한다. */
@Service
public class EmployeeExcelService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final List<String> REQUIRED_HEADERS = List.of(
            "이름", "사번", "생년월일", "성별", "사내메일", "부서", "직급", "입사년월일", "전화번호");
    private static final List<String> ALL_HEADERS = List.of(
            "이름", "사번", "생년월일", "성별", "사내메일", "부서", "직급", "입사년월일", "전화번호");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE.withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu.MM.dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuu/MM/dd").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT));

    private final EmployeeService employeeService;
    private final Validator validator;

    public EmployeeExcelService(EmployeeService employeeService, Validator validator) {
        this.employeeService = employeeService;
        this.validator = validator;
    }

    public byte[] createTemplate(AuthenticatedAccount principal) {
        employeeService.requireCompanyAdmin(principal);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("임직원 명단");
            Row header = sheet.createRow(0);
            for (int index = 0; index < ALL_HEADERS.size(); index++) {
                header.createCell(index, CellType.STRING).setCellValue(ALL_HEADERS.get(index));
                sheet.setColumnWidth(index, 18 * 256);
            }
            var textStyle = workbook.createCellStyle();
            textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));
            sheet.setDefaultColumnStyle(1, textStyle);
            sheet.setDefaultColumnStyle(8, textStyle);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "엑셀 양식을 만들지 못했어요.");
        }
    }

    public EmployeeExcelValidationResponse validate(AuthenticatedAccount principal, MultipartFile file) {
        ValidatedRows validation = validateRows(principal, file);
        return new EmployeeExcelValidationResponse(validation.totalCount(), validation.validRows().size(),
                validation.invalidCount(), validation.errors());
    }

    private ValidatedRows validateRows(AuthenticatedAccount principal, MultipartFile file) {
        employeeService.requireCompanyAdmin(principal);
        List<ParsedRow> rows = parse(file);
        List<String> employeeNos = rows.stream().map(row -> row.profile().employeeNo())
                .filter(value -> value != null && !value.isBlank()).toList();
        Set<String> existingEmployeeNos = employeeService.findActiveEmployeeNos(principal, employeeNos).stream()
                .map(this::normalizeEmployeeNo).collect(Collectors.toSet());
        Map<String, Long> countsByEmployeeNo = employeeNos.stream().map(this::normalizeEmployeeNo)
                .collect(Collectors.groupingBy(value -> value, Collectors.counting()));

        List<ParsedRow> validRows = new ArrayList<>();
        List<EmployeeExcelRowError> errors = new ArrayList<>();
        Set<Integer> invalidRows = new java.util.HashSet<>();
        for (ParsedRow row : rows) {
            List<EmployeeExcelRowError> rowErrors = new ArrayList<>(row.errors());
            String employeeNo = row.profile().employeeNo();
            String normalizedEmployeeNo = employeeNo == null ? null : normalizeEmployeeNo(employeeNo);
            if (normalizedEmployeeNo != null
                    && countsByEmployeeNo.getOrDefault(normalizedEmployeeNo, 0L) > 1) {
                rowErrors.add(new EmployeeExcelRowError(row.rowNumber(), "employeeNo", "DUPLICATE_EMPLOYEE_NO",
                        "엑셀 파일 안에서 사번이 중복돼요."));
            }
            if (normalizedEmployeeNo != null && existingEmployeeNos.contains(normalizedEmployeeNo)) {
                rowErrors.add(new EmployeeExcelRowError(row.rowNumber(), "employeeNo", "DUPLICATE_EMPLOYEE_NO",
                        "이미 등록된 사번이에요."));
            }
            if (rowErrors.isEmpty()) {
                validRows.add(row);
            } else {
                invalidRows.add(row.rowNumber());
                errors.addAll(rowErrors);
            }
        }
        return new ValidatedRows(rows.size(), List.copyOf(validRows), invalidRows.size(), List.copyOf(errors));
    }

    /** 각 정상 행을 별도 트랜잭션으로 저장해 일부 행 실패가 정상 행 저장을 되돌리지 않게 한다. */
    public EmployeeExcelRegistrationResponse register(AuthenticatedAccount principal, MultipartFile file) {
        ValidatedRows validation = validateRows(principal, file);
        List<EmployeeExcelRowError> errors = new ArrayList<>(validation.errors());
        Set<Integer> failedRows = new java.util.HashSet<>();
        errors.forEach(error -> failedRows.add(error.rowNumber()));
        int successCount = 0;
        for (ParsedRow row : validation.validRows()) {
            try {
                employeeService.register(principal, row.profile());
                successCount++;
            } catch (BusinessException exception) {
                if (exception.getErrorCode() != ErrorCode.DUPLICATE_RESOURCE) {
                    throw exception;
                }
                failedRows.add(row.rowNumber());
                errors.add(new EmployeeExcelRowError(row.rowNumber(), "employeeNo", "DUPLICATE_EMPLOYEE_NO",
                        "등록 직전에 같은 사번이 추가됐어요."));
            }
        }
        return new EmployeeExcelRegistrationResponse(validation.totalCount(), successCount,
                failedRows.size(), List.copyOf(errors));
    }

    private List<ParsedRow> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "엑셀 파일을 선택해 주세요.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, ".xlsx 파일만 등록할 수 있어요.");
        }
        try (InputStream input = file.getInputStream(); Workbook workbook = new XSSFWorkbook(input)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "엑셀 시트를 찾을 수 없어요.");
            }
            return parseSheet(workbook.getSheetAt(0), workbook);
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "올바른 .xlsx 파일인지 확인해 주세요.");
        }
    }

    private List<ParsedRow> parseSheet(Sheet sheet, Workbook workbook) {
        Row header = sheet.getRow(0);
        if (header == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "첫 번째 행에 엑셀 컬럼명이 필요해요.");
        }
        DataFormatter formatter = new DataFormatter(Locale.KOREAN);
        var evaluator = workbook.getCreationHelper().createFormulaEvaluator();
        Map<String, Integer> columns = new HashMap<>();
        for (Cell cell : header) {
            String name = formatter.formatCellValue(cell, evaluator).trim();
            if (!name.isEmpty()) {
                columns.put(name, cell.getColumnIndex());
            }
        }
        List<String> missingHeaders = REQUIRED_HEADERS.stream().filter(name -> !columns.containsKey(name)).toList();
        if (!missingHeaders.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "필수 컬럼을 찾을 수 없어요: " + String.join(", ", missingHeaders));
        }

        List<ParsedRow> rows = new ArrayList<>();
        for (int index = 1; index <= sheet.getLastRowNum(); index++) {
            Row row = sheet.getRow(index);
            if (row == null || isBlank(row, columns, formatter, evaluator)) {
                continue;
            }
            rows.add(parseRow(row, columns, formatter, evaluator));
        }
        return rows;
    }

    private ParsedRow parseRow(Row row, Map<String, Integer> columns, DataFormatter formatter,
            org.apache.poi.ss.usermodel.FormulaEvaluator evaluator) {
        List<EmployeeExcelRowError> errors = new ArrayList<>();
        String employeeNo = value(row, columns, "사번", formatter, evaluator);
        String name = value(row, columns, "이름", formatter, evaluator);
        String phoneNumber = value(row, columns, "전화번호", formatter, evaluator);
        String workEmail = value(row, columns, "사내메일", formatter, evaluator);
        String department = value(row, columns, "부서", formatter, evaluator);
        String jobTitle = value(row, columns, "직급", formatter, evaluator);
        Gender gender = parseGender(value(row, columns, "성별", formatter, evaluator));
        if (gender == null && !value(row, columns, "성별", formatter, evaluator).isBlank()) {
            errors.add(new EmployeeExcelRowError(row.getRowNum() + 1, "gender", "VALIDATION_FAILED",
                    "성별은 남/여 또는 MALE/FEMALE로 입력해 주세요."));
        }
        LocalDate birthDate = dateValue(row, columns, "생년월일", "birthDate", formatter, evaluator, errors);
        LocalDate joinedOn = dateValue(row, columns, "입사년월일", "joinedOn", formatter, evaluator, errors);

        EmployeeProfileRequest request = new EmployeeProfileRequest(employeeNo, name, phoneNumber, workEmail,
                birthDate, gender, department, jobTitle, joinedOn);
        Set<String> fieldsWithSpecificErrors = errors.stream()
                .map(EmployeeExcelRowError::field).collect(Collectors.toSet());
        for (ConstraintViolation<EmployeeProfileRequest> violation : validator.validate(request)) {
            if (!fieldsWithSpecificErrors.contains(violation.getPropertyPath().toString())) {
                errors.add(new EmployeeExcelRowError(row.getRowNum() + 1,
                        violation.getPropertyPath().toString(), "VALIDATION_FAILED", violation.getMessage()));
            }
        }
        return new ParsedRow(row.getRowNum() + 1, request, List.copyOf(errors));
    }

    private LocalDate dateValue(Row row, Map<String, Integer> columns, String header, String field,
            DataFormatter formatter, org.apache.poi.ss.usermodel.FormulaEvaluator evaluator,
            List<EmployeeExcelRowError> errors) {
        Integer column = columns.get(header);
        Cell cell = column == null ? null : row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String value = formatter.formatCellValue(cell, evaluator).trim();
        if (value.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (DateTimeParseException ignored) {
                // 다음 지원 형식으로 시도한다.
            }
        }
        errors.add(new EmployeeExcelRowError(row.getRowNum() + 1, field, "VALIDATION_FAILED",
                "날짜 형식이 올바르지 않거나 존재하지 않는 날짜예요. (예: 1990-01-15)"));
        return null;
    }

    private boolean isBlank(Row row, Map<String, Integer> columns, DataFormatter formatter,
            org.apache.poi.ss.usermodel.FormulaEvaluator evaluator) {
        return columns.values().stream().allMatch(column -> value(row, column, formatter, evaluator).isEmpty());
    }

    private String value(Row row, Map<String, Integer> columns, String header, DataFormatter formatter,
            org.apache.poi.ss.usermodel.FormulaEvaluator evaluator) {
        Integer column = columns.get(header);
        return column == null ? "" : value(row, column, formatter, evaluator);
    }

    private String value(Row row, int column, DataFormatter formatter,
            org.apache.poi.ss.usermodel.FormulaEvaluator evaluator) {
        Cell cell = row.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        return cell == null ? "" : formatter.formatCellValue(cell, evaluator).trim();
    }

    private Gender parseGender(String value) {
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "MALE", "남", "남자" -> Gender.MALE;
            case "FEMALE", "여", "여자" -> Gender.FEMALE;
            default -> null;
        };
    }

    private String normalizeEmployeeNo(String employeeNo) {
        return employeeNo.trim().toUpperCase(Locale.ROOT);
    }

    private record ParsedRow(int rowNumber, EmployeeProfileRequest profile,
            List<EmployeeExcelRowError> errors) {
    }

    private record ValidatedRows(int totalCount, List<ParsedRow> validRows, int invalidCount,
            List<EmployeeExcelRowError> errors) {
    }
}
