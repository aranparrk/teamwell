package com.teamwell.backend.examreminder;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.notification.DeliveryStatus;
import com.teamwell.backend.notification.NotificationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 기업 인사 담당자의 검진 독려 API(API-CORP-018, 019). */
@Tag(name = "검진 독려 API", description = "검진 독려 알림 발송, 발송 이력 조회, 실패 알림 재발송")
@Validated
@RestController
@RequestMapping("/api/v1/exam-notifications")
public class CorpExamReminderController {

    private final CorpExamReminderService reminderService;

    public CorpExamReminderController(CorpExamReminderService reminderService) {
        this.reminderService = reminderService;
    }

    @Operation(summary = "검진 독려 발송", description = "요청한 미수검 재직자에게 EXAM_REMINDER 웹 알림을 보냅니다.")
    @PostMapping
    public DataResponse<CorpExamReminderSendResponse> send(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody CorpExamReminderSendRequest request) {
        return DataResponse.of(reminderService.send(principal, request));
    }

    @Operation(summary = "검진 알림 이력 조회", description = "기업의 검진 알림 발송·열람 이력을 조건에 따라 페이지로 조회합니다.")
    @GetMapping("/history")
    public DataResponse<CorpExamReminderPageResponse> list(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @io.swagger.v3.oas.annotations.Parameter(description = "받는 임직원 ID", example = "101")
            @RequestParam(required = false) Long employeeId,
            @io.swagger.v3.oas.annotations.Parameter(description = "알림 종류", example = "EXAM_REMINDER")
            @RequestParam(required = false) NotificationType notificationType,
            @io.swagger.v3.oas.annotations.Parameter(description = "발송 상태", example = "FAILED")
            @RequestParam(required = false) DeliveryStatus deliveryStatus,
            @io.swagger.v3.oas.annotations.Parameter(description = "발송 시작일(YYYY-MM-DD)", example = "2026-12-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @io.swagger.v3.oas.annotations.Parameter(description = "발송 종료일(YYYY-MM-DD)", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @io.swagger.v3.oas.annotations.Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @io.swagger.v3.oas.annotations.Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return DataResponse.of(reminderService.list(principal, employeeId, notificationType, deliveryStatus,
                startDate, endDate, page, size));
    }

    @Operation(summary = "실패한 검진 독려 재발송", description = "본인 회사의 정기검진 독려 중 가장 최근 발송이 실패한 알림만 다시 보냅니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "재발송 시도 완료"),
            @ApiResponse(responseCode = "404", description = "알림을 찾을 수 없음"),
            @ApiResponse(responseCode = "409", description = "가장 최근 발송이 실패 상태가 아님")
    })
    @PostMapping("/{notificationId}/deliveries")
    public ResponseEntity<DataResponse<CorpExamReminderRetryResponse>> retry(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long notificationId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(reminderService.retry(principal, notificationId)));
    }
}
