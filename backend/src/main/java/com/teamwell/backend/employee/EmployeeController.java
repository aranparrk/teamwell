package com.teamwell.backend.employee;

import java.nio.charset.StandardCharsets;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "임직원 API", description = "임직원 등록, 임직원 목록 조회, 임직원 상세 조회, 임직원 정보 수정, 임직원 퇴사 처리")
@Validated
@RestController
@RequestMapping("/api/v1/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;
    private final EmployeeExcelService employeeExcelService;
    private final EmployeeOffboardingService employeeOffboardingService;

    @Operation(summary = "임직원 등록", description = "로그인한 기업에 임직원을 등록하고 올해 정기검진 대상을 생성합니다.")
    @ApiResponse(responseCode = "201", description = "임직원과 정기검진 대상 등록 완료")
    @ApiResponse(responseCode = "409", description = "같은 기업에 이미 등록된 사번 (DUPLICATE_RESOURCE)")
    @PostMapping
    public ResponseEntity<DataResponse<EmployeeResponse>> register(
            @Valid @RequestBody EmployeeProfileRequest request,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        EmployeeResponse response = employeeService.register(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(DataResponse.of(response));
    }

    @Operation(summary = "임직원 목록 조회", description = "로그인한 기업에 등록된 임직원 목록을 조회합니다.")
    @GetMapping
    public DataResponse<EmployeePageResponse> list(
            @Parameter(description = "이름 또는 사번 검색어", example = "E0001")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "고용 상태 (ACTIVE: 재직, RESIGNED: 퇴사)", example = "ACTIVE")
            @RequestParam(required = false) EmploymentStatus employmentStatus,
            @Parameter(description = "당해 정기검진 수검 상태", example = "NOT_EXAMINED")
            @RequestParam(required = false) AttendanceStatus attendanceStatus,
            @Parameter(description = "0부터 시작하는 페이지 번호", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "페이지당 항목 수 (1~100)", example = "10")
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        if (page < 0 || size < 1 || size > 100) {
            throw new com.teamwell.backend.global.error.BusinessException(
                    com.teamwell.backend.global.error.ErrorCode.VALIDATION_FAILED);
        }
        return DataResponse.of(employeeService.list(principal, keyword, employmentStatus, attendanceStatus, page, size));
    }

    @Operation(summary = "임직원 상세 조회", description = "로그인한 기업에 속한 임직원 한 명의 정보를 조회합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업의 임직원이 아님 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{employeeId}")
    public DataResponse<EmployeeResponse> getDetail(
            @PathVariable Long employeeId,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(employeeService.getDetail(principal, employeeId));
    }

    @Operation(summary = "임직원 정보 부분 수정", description = "로그인한 기업에 속한 임직원의 입력한 명부 항목만 수정합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업의 임직원이 아님 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "같은 기업에 이미 등록된 사번 (DUPLICATE_RESOURCE)")
    @PatchMapping("/{employeeId}")
    public DataResponse<EmployeeResponse> update(
            @PathVariable Long employeeId,
            @Valid @RequestBody EmployeeProfilePatchRequest request,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(employeeService.update(principal, employeeId, request));
    }

    @Operation(summary = "임직원 퇴사 처리", description = "임직원의 기업 소속을 종료하고 계정 로그인과 진행 중 사후관리를 함께 정리합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업의 재직 임직원이 아님 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "마지막 기업 인사 담당자는 퇴사 처리할 수 없음 (INVALID_STATE)")
    @PostMapping("/{employeeId}/offboarding")
    public DataResponse<EmployeeOffboardingResponse> resign(
            @PathVariable Long employeeId,
            @Valid @RequestBody EmployeeOffboardingRequest request,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(employeeOffboardingService.resign(principal, employeeId, request));
    }

    @Operation(summary = "임직원 엑셀 양식 다운로드", description = "임직원 일괄 등록에 사용할 .xlsx 양식을 내려받습니다.")
    @ApiResponse(responseCode = "200", description = "엑셀 양식 다운로드")
    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadExcelTemplate(
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        byte[] workbook = employeeExcelService.createTemplate(principal);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("teamwell-employee-template.xlsx", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(workbook);
    }

    @Operation(summary = "임직원 엑셀 등록 전 검증", description = "엑셀 행별 필수값, 형식, 기업 내 사번 중복을 확인합니다.")
    @PostMapping(value = "/bulk/validation", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DataResponse<EmployeeExcelValidationResponse> validateExcel(
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(employeeExcelService.validate(principal, file));
    }

    @Operation(summary = "임직원 엑셀 일괄 등록", description = "검증 후 정상 행만 등록하고 행별 처리 결과를 반환합니다.")
    @ApiResponse(responseCode = "201", description = "한 명 이상 등록 완료")
    @ApiResponse(responseCode = "200", description = "모든 행이 오류여서 등록된 임직원이 없음")
    @PostMapping(value = "/bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DataResponse<EmployeeExcelRegistrationResponse>> registerExcel(
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        EmployeeExcelRegistrationResponse response = employeeExcelService.register(principal, file);
        HttpStatus status = response.successCount() > 0 ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(DataResponse.of(response));
    }
}
