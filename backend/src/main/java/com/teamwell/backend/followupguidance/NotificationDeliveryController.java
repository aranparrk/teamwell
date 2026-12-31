package com.teamwell.backend.followupguidance;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 발송 실패 알림 다시 보내기 API(API-HEALTH-016). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "알림 발송 API", description = "발송 실패 알림 다시 보내기")
@Validated
@RestController
@RequestMapping("/api/v1/notifications/{notificationId}/deliveries")
public class NotificationDeliveryController {

    private final FollowUpGuidanceService followUpGuidanceService;

    public NotificationDeliveryController(FollowUpGuidanceService followUpGuidanceService) {
        this.followUpGuidanceService = followUpGuidanceService;
    }

    @Operation(summary = "발송 실패 알림 다시 보내기",
            description = "발송에 실패한 알림을 새로 만들지 않고 같은 알림으로 다시 보내며, 시도할 때마다 발송 기록을 남깁니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404",
            description = "없는 알림이거나 다른 기업·퇴사 직원의 알림, 보건 담당자가 만들지 않은 알림 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "이미 성공한 알림, 완료되었거나 취소된 사후관리 건의 안내 (INVALID_STATE)")
    @PostMapping
    public ResponseEntity<DataResponse<NotificationDeliveryRetryResponse>> retryDelivery(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long notificationId,
            @Valid @RequestBody(required = false) NotificationDeliveryRetryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(followUpGuidanceService.retry(principal, notificationId, request)));
    }
}
