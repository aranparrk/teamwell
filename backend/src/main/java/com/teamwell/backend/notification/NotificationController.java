package com.teamwell.backend.notification;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
 * 공통 알림 API(API-COMMON-001, 002). 로그인한 사람이면 역할과 상관없이 본인이 받은 알림만 본다.
 */
@Tag(name = "알림 API", description = "내 알림 목록 조회, 알림 읽음 처리")
@Validated
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Operation(summary = "내 알림 목록 조회", description = "본인이 받은 알림을 최신순으로 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<NotificationPageResponse> getMyNotifications(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "true면 안 읽은 알림만", example = "false")
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        return DataResponse.of(notificationService.list(principal, unreadOnly, page, size));
    }

    @Operation(summary = "알림 읽음 처리",
            description = "본인 알림을 처음 열었을 때 읽은 시각을 기록합니다. 이미 읽은 알림이면 기존 시각을 돌려줍니다.")
    @ApiResponse(responseCode = "404",
            description = "없는 알림이거나 발송되지 않았거나 다른 사람의 알림 (RESOURCE_NOT_FOUND)")
    @PatchMapping("/{notificationId}")
    public DataResponse<NotificationReadResponse> markRead(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long notificationId,
            @Valid @RequestBody NotificationReadRequest request
    ) {
        return DataResponse.of(notificationService.markRead(principal, notificationId));
    }
}
