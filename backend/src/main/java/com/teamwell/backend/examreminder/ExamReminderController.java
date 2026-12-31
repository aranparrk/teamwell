package com.teamwell.backend.examreminder;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 추가검진 미제출 재안내 API(API-HEALTH-019). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "추가검진 재안내 API", description = "추가검진 결과지 미제출 직원에게 다시 알리기")
@Validated
@RestController
@RequestMapping("/api/v1/exam-assignments/{assignmentId}/reminders")
public class ExamReminderController {

    private final ExamReminderService examReminderService;

    public ExamReminderController(ExamReminderService examReminderService) {
        this.examReminderService = examReminderService;
    }

    @Operation(summary = "추가검진 미제출 재안내",
            description = "제출 기한이 지났고 결과지를 내지 않았거나 반려 뒤 다시 내지 않은 직원에게 알림을 바로 보냅니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 건, 다른 기업·퇴사 직원의 건, 추가검진이 아닌 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "제출 기한 전, 이미 제출, 관리 중이 아닌 건 (INVALID_STATE)")
    @PostMapping
    public ResponseEntity<DataResponse<ExamReminderResponse>> remind(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(examReminderService.remind(principal, assignmentId)));
    }
}
