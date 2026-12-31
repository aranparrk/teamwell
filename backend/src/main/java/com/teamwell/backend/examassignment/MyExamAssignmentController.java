package com.teamwell.backend.examassignment;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 검진 일정 API(API-EMP-002~004). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 다룬다.
 */
@Tag(name = "내 검진 일정 API", description = "내 검진 일정 목록 조회, 내 검진 일정 상세 조회, 검진일 신고")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/exam-assignments")
public class MyExamAssignmentController {

    private final MyExamAssignmentService myExamAssignmentService;

    public MyExamAssignmentController(MyExamAssignmentService myExamAssignmentService) {
        this.myExamAssignmentService = myExamAssignmentService;
    }

    @Operation(summary = "내 검진 일정 목록 조회",
            description = "로그인한 임직원 본인의 정기·추가검진 일정과 수검 상태를 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<MyExamAssignmentPageResponse> getMyExamAssignments(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도(네 자리). 없으면 전체", example = "2026")
            @RequestParam(required = false)
            @Min(value = 1000, message = "검진 연도는 네 자리 숫자여야 합니다.")
            @Max(value = 9999, message = "검진 연도는 네 자리 숫자여야 합니다.") Integer examYear,
            @Parameter(description = "검진 종류. 없으면 전체", example = "REGULAR")
            @RequestParam(required = false) ExamType examType,
            @Parameter(description = "수검 상태. 없으면 전체", example = "NOT_EXAMINED")
            @RequestParam(required = false) AttendanceStatus attendanceStatus,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. dueOn, scheduledOn, examYear 뒤에 ,asc 또는 ,desc", example = "dueOn,desc")
            @RequestParam(defaultValue = "dueOn,desc")
            @Pattern(regexp = "^(dueOn|scheduledOn|examYear)(,(asc|desc))?$",
                    message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new MyExamAssignmentService.ListCondition(
                examYear, examType, attendanceStatus, page, size, sort);
        return DataResponse.of(myExamAssignmentService.list(principal, condition));
    }

    @Operation(summary = "내 검진 일정 상세 조회", description = "로그인한 임직원 본인의 검진 일정 한 건을 조회합니다.")
    @ApiResponse(responseCode = "404", description = "없는 일정이거나 다른 사람의 일정 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{assignmentId}")
    public DataResponse<MyExamAssignmentDetailResponse> getMyExamAssignment(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId
    ) {
        return DataResponse.of(myExamAssignmentService.getDetail(principal, assignmentId));
    }

    @Operation(summary = "검진일 신고",
            description = "본인이 검진받은 날짜를 신고해 수검 확인 대기로 바꿉니다. 확인 대기 중에 다시 신고하면 날짜만 바꿉니다.")
    @ApiResponse(responseCode = "404", description = "없는 일정이거나 다른 사람의 일정 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "이미 수검 완료되었거나 대상에서 제외된 일정 (INVALID_STATE)")
    @PatchMapping("/{assignmentId}/reported-date")
    public DataResponse<ReportedDateUpdateResponse> reportExamDate(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Valid @RequestBody ReportedDateUpdateRequest request
    ) {
        return DataResponse.of(
                myExamAssignmentService.reportExamDate(principal, assignmentId, request.examinedOn()));
    }
}
