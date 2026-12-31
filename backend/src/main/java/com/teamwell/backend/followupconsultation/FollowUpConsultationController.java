package com.teamwell.backend.followupconsultation;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 상담 일정 API(API-HEALTH-020, 021). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "상담 일정 API", description = "상담 일정 등록, 상담 완료·취소")
@Validated
@RestController
@RequestMapping("/api/v1")
public class FollowUpConsultationController {

    private final FollowUpConsultationService consultationService;

    public FollowUpConsultationController(FollowUpConsultationService consultationService) {
        this.consultationService = consultationService;
    }

    @Operation(summary = "상담 일정 등록",
            description = "관리 중인 사후관리 건에 상담 일정을 등록하고 직원에게 상담 알림을 바로 보냅니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 건이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "관리 중이 아닌 건 (INVALID_STATE)")
    @PostMapping("/follow-up-cases/{caseId}/consultations")
    public ResponseEntity<DataResponse<ConsultationCreateResponse>> createConsultation(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId,
            @Valid @RequestBody ConsultationCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(consultationService.create(principal, caseId, request)));
    }

    @Operation(summary = "상담 완료·취소",
            description = "예정된 상담을 메모와 함께 완료하거나 취소합니다. 되돌릴 수 없습니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 상담이거나 다른 기업·퇴사 직원의 상담 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "이미 완료·취소된 상담 (INVALID_STATE)")
    @PatchMapping("/follow-up-consultations/{consultationId}")
    public DataResponse<ConsultationUpdateResponse> updateConsultation(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long consultationId,
            @Valid @RequestBody ConsultationUpdateRequest request
    ) {
        return DataResponse.of(consultationService.update(principal, consultationId, request));
    }
}
