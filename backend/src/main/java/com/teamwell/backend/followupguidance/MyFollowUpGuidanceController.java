package com.teamwell.backend.followupguidance;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 사후관리 안내 API(API-EMP-011, 012). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 본다.
 */
@Tag(name = "내 사후관리 안내 API", description = "받은 사후관리 안내 목록 조회, 사후관리 안내 상세 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/follow-up-guidances")
public class MyFollowUpGuidanceController {

    private final MyFollowUpGuidanceService guidanceService;

    public MyFollowUpGuidanceController(MyFollowUpGuidanceService guidanceService) {
        this.guidanceService = guidanceService;
    }

    @Operation(summary = "내 사후관리 안내 목록 조회",
            description = "본인에게 발송된 사후관리 안내를 실천 항목 완료 수와 함께 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<MyFollowUpGuidancePageResponse> getMyGuidances(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "제목 검색어. 없으면 전체", example = "안내")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. sentAt 뒤에 ,asc 또는 ,desc", example = "sentAt,desc")
            @RequestParam(defaultValue = "sentAt,desc")
            @Pattern(regexp = "^sentAt(,(asc|desc))?$", message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new MyFollowUpGuidanceService.ListCondition(keyword, page, size, sort);
        return DataResponse.of(guidanceService.list(principal, condition));
    }

    @Operation(summary = "내 사후관리 안내 상세 조회",
            description = "본인에게 발송된 안내의 본문과 실천 체크리스트를 조회합니다. 읽음 처리는 하지 않습니다.")
    @ApiResponse(responseCode = "404",
            description = "없는 안내이거나 발송되지 않았거나 다른 사람의 안내 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{notificationId}")
    public DataResponse<MyFollowUpGuidanceDetailResponse> getMyGuidance(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long notificationId
    ) {
        return DataResponse.of(guidanceService.getDetail(principal, notificationId));
    }
}
