package com.teamwell.backend.examassignment;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ReviewStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "기업 검진 대상 API", description = "기업 정기검진 대상 지정, 목록 조회, 마감일 변경")
@Validated
@RestController
@RequestMapping("/api/v1/exam-assignments")
@RequiredArgsConstructor
public class CorpExamAssignmentController {

    private final CorpExamAssignmentService service;

    @Operation(summary = "정기검진 대상 지정", description = "올해 재직 임직원 중 아직 정기검진 할당이 없는 직원에게 대상을 지정합니다.")
    @PostMapping("/regular")
    public DataResponse<CorpExamAssignmentTargetResponse> assignRegular(
            @AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(service.assignRegular(principal));
    }

    @Operation(summary = "정기검진 대상 목록 조회", description = "올해 정기검진 대상과 수검, 결과지 제출, 검수 상태를 조회합니다.")
    @GetMapping
    public DataResponse<CorpExamAssignmentPageResponse> list(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "부서명") @RequestParam(required = false) String department,
            @Parameter(description = "직급") @RequestParam(required = false) String jobTitle,
            @Parameter(description = "수검 상태") @RequestParam(required = false) AttendanceStatus attendanceStatus,
            @Parameter(description = "결과지 검수 상태") @RequestParam(required = false) ReviewStatus reviewStatus,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return DataResponse.of(service.list(principal, department, jobTitle, attendanceStatus, reviewStatus, page, size));
    }

    @Operation(summary = "직원별 검진 마감일 변경", description = "같은 기업 정기검진 대상의 마감일을 변경합니다.")
    @ApiResponse(responseCode = "404", description = "해당 기업에 속하지 않는 대상")
    @PatchMapping("/{assignmentId}/due-date")
    public DataResponse<CorpExamAssignmentListItemResponse> changeDueDate(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Valid @RequestBody DueDateRequest request) {
        return DataResponse.of(service.changeDueDate(principal, assignmentId, request.dueOn()));
    }

    public record DueDateRequest(
            @io.swagger.v3.oas.annotations.media.Schema(description = "마감일. null이면 마감일을 비웁니다.", example = "2027-12-31")
            LocalDate dueOn) {
    }
}
