package com.teamwell.backend.examsubmission;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
 * 임직원 본인의 검진 결과 API(API-EMP-008, 009). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 본다.
 */
@Tag(name = "내 검진 결과 API", description = "내 검진 결과 목록 조회, 내 검진 결과 상세 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/exam-results")
public class MyExamResultController {

    private final MyExamResultService myExamResultService;

    public MyExamResultController(MyExamResultService myExamResultService) {
        this.myExamResultService = myExamResultService;
    }

    @Operation(summary = "내 검진 결과 목록 조회",
            description = "현재 소속에서 검수 승인된 본인 검진 결과를 판정과 함께 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<MyExamResultPageResponse> getMyExamResults(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도(네 자리). 없으면 전체", example = "2026")
            @RequestParam(required = false)
            @Min(value = 1000, message = "검진 연도는 네 자리 숫자여야 합니다.")
            @Max(value = 9999, message = "검진 연도는 네 자리 숫자여야 합니다.") Integer examYear,
            @Parameter(description = "종합 소견 검색어. 없으면 전체", example = "예시")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. examinedOn, examYear 뒤에 ,asc 또는 ,desc", example = "examinedOn,desc")
            @RequestParam(defaultValue = "examinedOn,desc")
            @Pattern(regexp = "^(examinedOn|examYear)(,(asc|desc))?$",
                    message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new MyExamResultService.ListCondition(examYear, keyword, page, size, sort);
        return DataResponse.of(myExamResultService.list(principal, condition));
    }

    @Operation(summary = "내 검진 결과 상세 조회",
            description = "검수 승인된 본인 검진 결과의 판정, 검사 수치, 종합 소견을 조회하고 열람 기록을 남깁니다.")
    @ApiResponse(responseCode = "404",
            description = "없는 결과이거나 승인되지 않은 결과, 다른 사람의 결과 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{submissionId}")
    public DataResponse<MyExamResultDetailResponse> getMyExamResult(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long submissionId,
            HttpServletRequest request
    ) {
        return DataResponse.of(myExamResultService.getDetail(principal, submissionId, request.getRemoteAddr()));
    }
}
