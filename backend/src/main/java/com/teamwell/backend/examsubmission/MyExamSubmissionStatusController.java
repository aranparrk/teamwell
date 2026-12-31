package com.teamwell.backend.examsubmission;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 제출 상태 API(API-EMP-007).
 */
@Tag(name = "내 제출 상태 API", description = "제출·추출·검수 상태 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/submissions")
public class MyExamSubmissionStatusController {

    private final MyExamSubmissionService myExamSubmissionService;

    public MyExamSubmissionStatusController(MyExamSubmissionService myExamSubmissionService) {
        this.myExamSubmissionService = myExamSubmissionService;
    }

    @Operation(summary = "제출·추출·검수 상태 조회",
            description = "본인이 낸 결과지 한 장의 추출 상태와 가장 최근 검수 결과를 조회합니다.")
    @ApiResponse(responseCode = "404", description = "없는 제출이거나 다른 사람의 제출 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{submissionId}/status")
    public DataResponse<MyExamSubmissionStatusResponse> getMySubmissionStatus(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long submissionId
    ) {
        return DataResponse.of(myExamSubmissionService.getStatus(principal, submissionId));
    }
}
