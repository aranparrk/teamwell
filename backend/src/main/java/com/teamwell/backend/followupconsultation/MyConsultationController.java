package com.teamwell.backend.followupconsultation;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * 임직원 본인의 상담 일정 API(API-EMP-014). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 본다.
 */
@Tag(name = "내 상담 일정 API", description = "내 상담 일정 목록 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/consultations")
public class MyConsultationController {

    private final MyConsultationService consultationService;

    public MyConsultationController(MyConsultationService consultationService) {
        this.consultationService = consultationService;
    }

    @Operation(summary = "내 상담 일정 목록 조회",
            description = "보건 담당자가 등록한 본인의 상담 일정을 예정·완료·취소 상태와 함께 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<MyConsultationPageResponse> getMyConsultations(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "상담 상태. 없으면 전체", example = "SCHEDULED")
            @RequestParam(required = false) ConsultationStatus status,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. scheduledAt 뒤에 ,asc 또는 ,desc", example = "scheduledAt,desc")
            @RequestParam(defaultValue = "scheduledAt,desc")
            @Pattern(regexp = "^scheduledAt(,(asc|desc))?$", message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new MyConsultationService.ListCondition(status, page, size, sort);
        return DataResponse.of(consultationService.list(principal, condition));
    }
}
