package com.teamwell.backend.examsubmission;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이직한 임직원이 이전 직장에서 받은 본인 검진 결과 API(API-EMP-010). 한 건의 상세는 API-EMP-009로 본다.
 */
@Tag(name = "이전 직장 검진 결과 API", description = "이전 직장 검진 결과 목록 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/previous-exam-results")
public class MyPreviousExamResultController {

    private final MyExamResultService myExamResultService;

    public MyPreviousExamResultController(MyExamResultService myExamResultService) {
        this.myExamResultService = myExamResultService;
    }

    @Operation(summary = "이전 직장 검진 결과 목록 조회",
            description = "이전 소속에서 검수 승인된 본인 검진 결과를 페이지 단위로 조회하고, 보여 준 결과마다 열람 기록을 남깁니다.")
    @GetMapping
    public DataResponse<MyPreviousExamResultPageResponse> getMyPreviousExamResults(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "이전 회사명 검색어. 없으면 전체", example = "예시")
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
                    message = "정렬 값을 확인해 주세요.") String sort,
            HttpServletRequest request
    ) {
        var condition = new MyExamResultService.PreviousListCondition(keyword, page, size, sort);
        return DataResponse.of(myExamResultService.listPrevious(principal, condition, request.getRemoteAddr()));
    }
}
