package com.teamwell.backend.followupguidance;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 실천 체크리스트 API(API-EMP-013).
 */
@Tag(name = "내 실천 체크리스트 API", description = "실천 항목 완료·해제")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/checklist-items")
public class MyChecklistItemController {

    private final MyFollowUpGuidanceService guidanceService;

    public MyChecklistItemController(MyFollowUpGuidanceService guidanceService) {
        this.guidanceService = guidanceService;
    }

    @Operation(summary = "실천 항목 완료·해제",
            description = "본인의 실천 항목을 완료하거나 해제하고 완료 시각을 돌려줍니다. 같은 값을 다시 보내면 기존 값을 그대로 줍니다.")
    @ApiResponse(responseCode = "404", description = "없는 항목이거나 다른 사람의 항목 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "완료되었거나 취소된 사후관리의 항목 (INVALID_STATE)")
    @PatchMapping("/{itemId}")
    public DataResponse<ChecklistItemUpdateResponse> updateMyChecklistItem(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long itemId,
            @Valid @RequestBody ChecklistItemUpdateRequest request
    ) {
        return DataResponse.of(guidanceService.updateChecklistItem(principal, itemId, request.completed()));
    }
}
