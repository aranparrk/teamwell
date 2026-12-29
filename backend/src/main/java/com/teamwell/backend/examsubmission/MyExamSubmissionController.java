package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.util.List;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 임직원 본인의 결과지 제출·이력 API(API-EMP-005, 006). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 다룬다.
 */
@Tag(name = "내 검진 결과 제출 API", description = "결과지(PDF·사진) 제출·재제출, 제출 이력 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/exam-assignments/{assignmentId}/submissions")
public class MyExamSubmissionController {

    private final MyExamSubmissionService myExamSubmissionService;

    public MyExamSubmissionController(MyExamSubmissionService myExamSubmissionService) {
        this.myExamSubmissionService = myExamSubmissionService;
    }

    @Operation(summary = "제출 이력 조회",
            description = "본인 검진 건에 낸 결과지를 검수 상태와 함께 페이지 단위로 조회합니다.")
    @ApiResponse(responseCode = "404", description = "없는 일정이거나 다른 사람의 일정 (RESOURCE_NOT_FOUND)")
    @GetMapping
    public DataResponse<MyExamSubmissionPageResponse> getMyExamSubmissions(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Parameter(description = "파일명 검색어. 없으면 전체", example = "result")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. submittedAt 뒤에 ,asc 또는 ,desc", example = "submittedAt,desc")
            @RequestParam(defaultValue = "submittedAt,desc")
            @Pattern(regexp = "^submittedAt(,(asc|desc))?$", message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new MyExamSubmissionService.HistoryCondition(keyword, page, size, sort);
        return DataResponse.of(myExamSubmissionService.getHistory(principal, assignmentId, condition));
    }

    @Operation(summary = "결과지 제출·재제출",
            description = "건강정보 동의를 받아 본인 검진 건에 결과지(PDF 1개 또는 사진 여러 장)를 내고 추출 대기 상태로 접수합니다.")
    @ApiResponse(responseCode = "404", description = "없는 일정이거나 다른 사람의 일정 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "동의문 버전이 다름 (CONSENT_VERSION_MISMATCH), "
            + "추출 중·검수 대기·승인 상태라 다시 낼 수 없음 (INVALID_STATE)")
    @ApiResponse(responseCode = "413", description = "PDF·사진 한 장이 10MB 초과, 사진 합계 50MB 초과, "
            + "합친 PDF가 10MB 초과 (FILE_TOO_LARGE)")
    @ApiResponse(responseCode = "415", description = "PDF·JPG·PNG가 아니거나 읽을 수 없는 파일, "
            + "사진 제출을 끈 서버에 사진을 보냄 (UNSUPPORTED_MEDIA_TYPE)")
    @ApiResponse(responseCode = "503", description = "파일 저장소를 쓸 수 없음 (SERVICE_UNAVAILABLE)")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DataResponse<MyExamSubmissionResponse>> submitExamResult(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long assignmentId,
            @Parameter(description = "결과지 PDF(10MB 이하). photos와 둘 중 하나만 보냅니다.")
            @RequestParam(required = false) MultipartFile file,
            @Parameter(description = "결과지 사진(JPG·PNG, 최대 10장, 한 장 10MB, 합계 50MB). 보낸 순서가 PDF 쪽 순서입니다.")
            @RequestParam(required = false) List<MultipartFile> photos,
            @Parameter(description = "검진일. 오늘 또는 과거. 모르면 생략", example = "2026-12-15")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate examinedOn,
            @Parameter(description = "이번 제출의 건강정보 처리 동의. true만 허용", example = "true")
            @RequestParam(required = false)
            @NotNull(message = "건강정보 처리에 동의해 주세요.")
            @AssertTrue(message = "건강정보 처리에 동의해 주세요.") Boolean consentAgreed,
            @Parameter(description = "화면에 보여 준 동의문 버전", example = "v0.2")
            @RequestParam(required = false)
            @NotBlank(message = "동의문 버전이 없습니다. 화면을 새로 불러와 주세요.")
            @Size(max = 30, message = "동의문 버전은 30자 이내여야 합니다.") String consentPolicyVersion
    ) {
        var command = new MyExamSubmissionService.SubmitCommand(file, photos, examinedOn, consentPolicyVersion);
        return ResponseEntity.accepted()
                .body(DataResponse.of(myExamSubmissionService.submit(principal, assignmentId, command)));
    }
}
