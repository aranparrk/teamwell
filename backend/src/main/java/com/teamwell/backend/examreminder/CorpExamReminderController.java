package com.teamwell.backend.examreminder;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 기업 인사 담당자의 검진 독려 API(API-CORP-018, 019). */
@Tag(name = "검진 독려 API", description = "검진 독려 알림 발송, 발송 이력 조회")
@Validated
@RestController
@RequestMapping("/api/v1/exam-reminders")
public class CorpExamReminderController {

    private final CorpExamReminderService reminderService;

    public CorpExamReminderController(CorpExamReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Operation(summary = "검진 독려 발송", description = "올해 미수검 재직자의 정기검진 일정으로 웹 알림을 보냅니다.")
    @ApiResponse(responseCode = "201", description = "요청한 대상별 검진 독려 발송 결과")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CorpExamReminderSendResponse> send(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody CorpExamReminderSendRequest request) {
        return DataResponse.of(reminderService.send(principal, request));
    }

    @Operation(summary = "검진 독려 발송 이력 조회", description = "기업의 검진 독려 알림 발송·열람 이력을 페이지로 조회합니다.")
    @GetMapping
    public DataResponse<CorpExamReminderPageResponse> list(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @io.swagger.v3.oas.annotations.Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @io.swagger.v3.oas.annotations.Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return DataResponse.of(reminderService.list(principal, page, size));
    }
}
