package com.teamwell.backend.followupguidance;

import java.time.LocalDate;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import com.teamwell.backend.notification.DeliveryStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 안내 발송 이력 API(API-HEALTH-017, 018). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "사후관리 안내 이력 API", description = "사후관리 안내 발송 이력 목록 조회, 사후관리 안내 발송 상세 조회")
@Validated
@RestController
@RequestMapping("/api/v1/follow-up-guidances")
public class FollowUpGuidanceHistoryController {

    private final FollowUpGuidanceHistoryService historyService;

    public FollowUpGuidanceHistoryController(FollowUpGuidanceHistoryService historyService) {
        this.historyService = historyService;
    }

    @Operation(summary = "안내 발송 이력 목록 조회",
            description = "기간 안의 사후관리 안내를 발송에 실패한 건까지 목록으로 주고, 발송 성공 건수와 확인율을 함께 조회합니다.")
    @GetMapping
    public DataResponse<FollowUpGuidancePageResponse> getGuidances(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "시작일(YYYY-MM-DD, 한국 날짜). 없으면 종료일에서 30일 전", example = "2026-12-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "종료일(YYYY-MM-DD, 한국 날짜). 없으면 오늘", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "열람 상태. 없으면 전체", example = "UNREAD")
            @RequestParam(required = false) GuidanceReadStatus readStatus,
            @Parameter(description = "true면 안내 후 7일이 지나도 열지 않은 건만", example = "false")
            @RequestParam(required = false) Boolean unreadOver7Days,
            @Parameter(description = "발송 상태. 없으면 전체", example = "FAILED")
            @RequestParam(required = false) DeliveryStatus deliveryStatus,
            @Parameter(description = "이름 또는 사번", example = "홍길동")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        var condition = new FollowUpGuidanceHistoryService.ListCondition(from, to, readStatus, unreadOver7Days,
                deliveryStatus, keyword, page, size);
        return DataResponse.of(historyService.list(principal, condition));
    }

    @Operation(summary = "안내 발송 상세 조회",
            description = "실제로 보낸 제목·본문, 발송 시도별 결과, 직원이 처음 연 시각을 조회하고 열람 기록을 남깁니다. 직원의 확인 완료는 바뀌지 않습니다.")
    @ApiResponse(responseCode = "404",
            description = "없는 알림이거나 사후관리 안내가 아니거나 다른 기업·퇴사 직원의 안내 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{notificationId}")
    public DataResponse<FollowUpGuidanceDetailResponse> getGuidance(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long notificationId,
            HttpServletRequest request
    ) {
        return DataResponse.of(historyService.getDetail(principal, notificationId, request.getRemoteAddr()));
    }
}
