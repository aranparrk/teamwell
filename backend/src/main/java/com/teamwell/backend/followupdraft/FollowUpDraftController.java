package com.teamwell.backend.followupdraft;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 안내 초안 API(API-HEALTH-011~014). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 * 초안 생성은 사후관리 건 아래 주소(/follow-up-cases/{caseId}/drafts)라서 클래스에는 /api/v1까지만 둔다.
 */
@Tag(name = "안내 초안 API", description = "AI 안내 초안 생성, 안내 초안 목록 조회, 안내 초안 상세 조회, 안내 초안 저장·검토 완료")
@Validated
@RestController
@RequestMapping("/api/v1")
public class FollowUpDraftController {

    private final FollowUpDraftService followUpDraftService;

    public FollowUpDraftController(FollowUpDraftService followUpDraftService) {
        this.followUpDraftService = followUpDraftService;
    }

    @Operation(summary = "AI 안내 초안 생성",
            description = "사후관리 건의 판정과 검사 수치로 AI에게 안내문 초안을 만들게 하고 새 초안으로 저장합니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 사후관리 건이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "완료되었거나 취소된 사후관리 건 (INVALID_STATE)")
    @ApiResponse(responseCode = "503", description = "AI 서비스 오류, 시간 초과(60초), 아직 연결되지 않음 (SERVICE_UNAVAILABLE)")
    @PostMapping("/follow-up-cases/{caseId}/drafts")
    public ResponseEntity<DataResponse<FollowUpDraftCreateResponse>> createDraft(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(followUpDraftService.create(principal, caseId)));
    }

    @Operation(summary = "직접 작성 안내문 만들기",
            description = "판정별 기본 문장을 채운 안내문을 AI 없이 만듭니다. 안 보낸 직접 작성 안내문이 있으면 그것을 돌려줍니다(200).")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 사후관리 건이거나 다른 기업·퇴사 직원의 건 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "완료·취소된 건이거나 판정이 없음 (INVALID_STATE)")
    @PostMapping("/follow-up-cases/{caseId}/manual-drafts")
    public ResponseEntity<DataResponse<FollowUpManualDraftCreateResponse>> createManualDraft(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long caseId
    ) {
        FollowUpDraftService.ManualDraft draft = followUpDraftService.createManual(principal, caseId);
        return ResponseEntity.status(draft.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(DataResponse.of(new FollowUpManualDraftCreateResponse(draft.draftId())));
    }

    @Operation(summary = "안내 초안 목록 조회",
            description = "같은 기업 재직 직원의 안내 초안을 최신순으로 조회합니다. 발송에 성공한 적 없는 초안만 거를 수 있습니다.")
    @GetMapping("/follow-up-drafts")
    public DataResponse<FollowUpDraftPageResponse> getDrafts(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "true면 발송에 성공한 적 없는 초안 중 안내 전·관리 중 건의 것만", example = "true")
            @RequestParam(defaultValue = "false") boolean unsent,
            @Parameter(description = "특정 사후관리 건의 초안만. 없으면 전체", example = "901")
            @RequestParam(required = false) Long caseId,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size
    ) {
        return DataResponse.of(followUpDraftService.list(principal, unsent, caseId, page, size));
    }

    @Operation(summary = "안내 초안 상세 조회",
            description = "초안의 AI 원본, 수정본, 참고 근거와 대상자의 판정·소견을 조회하고 열람 기록을 남깁니다.")
    @ApiResponse(responseCode = "404", description = "없는 초안이거나 다른 기업·퇴사 직원의 초안 (RESOURCE_NOT_FOUND)")
    @GetMapping("/follow-up-drafts/{draftId}")
    public DataResponse<FollowUpDraftDetailResponse> getDraft(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long draftId,
            HttpServletRequest request
    ) {
        return DataResponse.of(followUpDraftService.getDetail(principal, draftId, request.getRemoteAddr()));
    }

    @Operation(summary = "안내 초안 저장·검토 완료",
            description = "초안의 수정본을 임시 저장하거나 검토 완료로 저장합니다. AI 원본은 그대로 둡니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 초안이거나 다른 기업·퇴사 직원의 초안 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "이미 발송한 초안, 완료되었거나 취소된 사후관리 건 (INVALID_STATE)")
    @PatchMapping("/follow-up-drafts/{draftId}")
    public DataResponse<FollowUpDraftUpdateResponse> updateDraft(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long draftId,
            @Valid @RequestBody FollowUpDraftUpdateRequest request
    ) {
        return DataResponse.of(followUpDraftService.update(principal, draftId, request));
    }
}
