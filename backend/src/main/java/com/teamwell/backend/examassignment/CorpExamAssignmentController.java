package com.teamwell.backend.examassignment;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "기업 검진 대상 API", description = "기업 정기검진 대상 지정, 목록 및 엑셀 조회, 마감일 및 수검 상태 변경")
@Validated
@RestController
@RequestMapping("/api/v1/exam-assignments")
@RequiredArgsConstructor
public class CorpExamAssignmentController {

    private final CorpExamAssignmentService service;
    private final CorpExamAssignmentExcelService excelService;

    @Operation(summary = "정기검진 대상 지정", description = "검진 연도와 마감일, 선택한 임직원을 정기검진 대상으로 지정합니다.")
    @ApiResponse(responseCode = "404", description = "선택한 임직원이 해당 기업에 속하지 않거나 재직 중이 아님")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CorpExamAssignmentTargetResponse> assignRegular(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody CorpExamAssignmentCreateRequest request) {
        return DataResponse.of(service.assignRegular(principal, request));
    }

    @Operation(summary = "정기검진 대상 목록 조회", description = "검진 연도의 정기검진 대상과 수검, 결과지 제출, 검수 상태를 조회합니다.")
    @GetMapping
    public DataResponse<CorpExamAssignmentPageResponse> list(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도", example = "2027") @RequestParam(required = false) Integer examYear,
            @Parameter(description = "이름 또는 사번 검색어", example = "E0001")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "부서명") @RequestParam(required = false) String department,
            @Parameter(description = "직급") @RequestParam(required = false) String jobTitle,
            @Parameter(description = "수검 상태") @RequestParam(required = false) AttendanceStatus attendanceStatus,
            @Parameter(description = "결과지 검수 상태") @RequestParam(required = false) CorpExamReviewStatus reviewStatus,
            @Parameter(description = "0부터 시작하는 페이지", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "페이지 크기", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return DataResponse.of(service.list(principal, examYear, keyword, department, jobTitle,
                attendanceStatus, reviewStatus, page, size));
    }

    @Operation(summary = "검진 현황 엑셀 다운로드", description = "현재 선택한 연도와 검색 조건에 맞는 정기검진 현황을 엑셀로 내려받습니다.")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도", example = "2027") @RequestParam(required = false) Integer examYear,
            @Parameter(description = "이름 또는 사번 검색어", example = "E0001") @RequestParam(required = false) String keyword,
            @Parameter(description = "부서명") @RequestParam(required = false) String department,
            @Parameter(description = "직급") @RequestParam(required = false) String jobTitle,
            @Parameter(description = "수검 상태") @RequestParam(required = false) AttendanceStatus attendanceStatus,
            @Parameter(description = "결과지 검수 상태") @RequestParam(required = false) CorpExamReviewStatus reviewStatus) {
        int year = examYear == null ? LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear() : examYear;
        List<CorpExamAssignmentListItemResponse> assignments = service.export(principal, examYear, keyword,
                department, jobTitle, attendanceStatus, reviewStatus);
        byte[] workbook = excelService.createWorkbook(assignments);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("teamwell-exam-status-" + year + ".xlsx", StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(workbook);
    }

    @Operation(summary = "정기검진 공통 마감일 변경", description = "검진 연도의 정기검진 대상 마감일을 한 번에 변경하고 제외 ID는 건너뜁니다.")
    @PatchMapping("/due-date")
    public DataResponse<CorpExamAssignmentBulkDueDateResponse> changeDueDateForYear(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody CorpExamAssignmentBulkDueDateRequest request) {
        return DataResponse.of(service.changeDueDateForYear(
                principal, request.examYear(), request.dueOn(), request.excludeAssignmentIds()));
    }

    @Operation(summary = "검진 대상 마감일 변경", description = "같은 기업 정기검진 대상의 마감일을 변경합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업에 속하지 않는 대상")
    @PatchMapping("/{assignmentId}")
    public DataResponse<CorpExamAssignmentListItemResponse> changeDueDate(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Valid @RequestBody DueDateRequest request) {
        return DataResponse.of(service.changeDueDate(principal, assignmentId, request.dueOn()));
    }

    @Operation(summary = "정기검진 수검 상태 확정", description = "임직원이 신고한 검진일을 확인하고 수검 상태를 확정합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업에 속하지 않는 검진 대상")
    @ApiResponse(responseCode = "409", description = "추가검진 대상 (INVALID_STATE)")
    @PatchMapping("/{assignmentId}/attendance")
    public DataResponse<CorpExamAssignmentListItemResponse> confirmAttendance(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Valid @RequestBody AttendanceConfirmationRequest request) {
        return DataResponse.of(service.confirmAttendance(principal, assignmentId, request.attendanceStatus()));
    }

    public record DueDateRequest(
            @io.swagger.v3.oas.annotations.media.Schema(description = "변경할 마감일", example = "2027-12-31")
            @NotNull(message = "마감일을 입력해 주세요.")
            LocalDate dueOn) {
    }

    public record AttendanceConfirmationRequest(
            @io.swagger.v3.oas.annotations.media.Schema(description = "확정할 수검 상태", example = "COMPLETED")
            @NotNull(message = "수검 상태를 선택해 주세요.")
            AttendanceStatus attendanceStatus) {
    }
}
