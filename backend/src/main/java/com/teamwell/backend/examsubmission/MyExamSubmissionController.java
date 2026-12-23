package com.teamwell.backend.examsubmission;

import java.time.LocalDate;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 임직원 본인의 결과지 제출 API(API-EMP-005). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 낸다.
 */
@Tag(name = "내 검진 결과 제출 API", description = "결과 PDF 제출·재제출")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/exam-assignments/{assignmentId}/submissions")
public class MyExamSubmissionController {

    private final MyExamSubmissionService myExamSubmissionService;

    public MyExamSubmissionController(MyExamSubmissionService myExamSubmissionService) {
        this.myExamSubmissionService = myExamSubmissionService;
    }

    @Operation(summary = "결과 PDF 제출·재제출",
            description = "건강정보 동의를 받아 본인 검진 건에 결과지 PDF를 내고 추출 대기 상태로 접수합니다.")
    @ApiResponse(responseCode = "404", description = "없는 일정이거나 다른 사람의 일정 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "동의문 버전이 다름 (CONSENT_VERSION_MISMATCH), "
            + "추출 중·검수 대기·승인 상태라 다시 낼 수 없음 (INVALID_STATE)")
    @ApiResponse(responseCode = "413", description = "10MB를 넘는 파일 (FILE_TOO_LARGE)")
    @ApiResponse(responseCode = "415", description = "PDF가 아닌 파일 (UNSUPPORTED_MEDIA_TYPE)")
    @ApiResponse(responseCode = "503", description = "파일 저장소를 쓸 수 없음 (SERVICE_UNAVAILABLE)")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DataResponse<MyExamSubmissionResponse>> submitExamResult(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Parameter(description = "결과지 PDF(10MB 이하)")
            @RequestParam(required = false) @NotNull(message = "PDF 파일을 선택해 주세요.") MultipartFile file,
            @Parameter(description = "검진일. 오늘 또는 과거. 모르면 생략", example = "2026-12-15")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate examinedOn,
            @Parameter(description = "이번 제출의 건강정보 처리 동의. true만 허용", example = "true")
            @RequestParam(required = false)
            @NotNull(message = "건강정보 처리에 동의해 주세요.")
            @AssertTrue(message = "건강정보 처리에 동의해 주세요.") Boolean consentAgreed,
            @Parameter(description = "화면에 보여 준 동의문 버전", example = "v0.1")
            @RequestParam(required = false)
            @NotBlank(message = "동의문 버전이 없습니다. 화면을 새로 불러와 주세요.")
            @Size(max = 30, message = "동의문 버전은 30자 이내여야 합니다.") String consentPolicyVersion
    ) {
        var command = new MyExamSubmissionService.SubmitCommand(file, examinedOn, consentPolicyVersion);
        return ResponseEntity.accepted()
                .body(DataResponse.of(myExamSubmissionService.submit(principal, assignmentId, command)));
    }
}
