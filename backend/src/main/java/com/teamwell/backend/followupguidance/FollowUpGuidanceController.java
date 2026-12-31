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
 * 보건 담당자의 사후관리 안내 발송 API(API-HEALTH-015). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "사후관리 안내 API", description = "사후관리 안내 발송, 사후관리 재안내")
@Validated
@RestController
@RequestMapping("/api/v1/follow-up-cases/{caseId}/guidances")
public class FollowUpGuidanceController {

    private final FollowUpGuidanceService followUpGuidanceService;

    public FollowUpGuidanceController(FollowUpGuidanceService followUpGuidanceService) {
        this.followUpGuidanceService = followUpGuidanceService;
    }

    @Operation(summary = "사후관리 안내 발송·재안내",
            description = "검토 완료된 초안으로 직원에게 사후관리 안내 알림을 만들어 바로 보냅니다. 같은 초안으로 다시 보내면 재안내입니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 건·초안이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409",
            description = "검토 완료 전 초안, 다른 건의 초안, 완료되었거나 취소된 건 (INVALID_STATE)")
    @PostMapping
    public ResponseEntity<DataResponse<FollowUpGuidanceSendResponse>> sendGuidance(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId,
            @Valid @RequestBody FollowUpGuidanceSendRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(followUpGuidanceService.send(principal, caseId, request)));
    }
}
