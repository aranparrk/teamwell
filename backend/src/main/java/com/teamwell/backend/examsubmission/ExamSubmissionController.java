package com.teamwell.backend.examsubmission;

import java.nio.charset.StandardCharsets;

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
import jakarta.validation.constraints.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 보건 담당자의 검진 결과 API(API-HEALTH-001~004). 접근 역할은 SecurityConfig가 HEALTH_MANAGER로 막는다.
 */
@Tag(name = "검진 결과 API",
        description = "검진 결과 목록 조회, 검진 결과 상세 조회, 원본 PDF 보기·내려받기, 결과지 승인·반려·승인 취소")
@Validated
@RestController
@RequestMapping("/api/v1/exam-submissions")
public class ExamSubmissionController {

    private final ExamSubmissionService examSubmissionService;
    private final ExamSubmissionReviewService reviewService;

    public ExamSubmissionController(ExamSubmissionService examSubmissionService,
            ExamSubmissionReviewService reviewService) {
        this.examSubmissionService = examSubmissionService;
        this.reviewService = reviewService;
    }

    @Operation(summary = "검진 결과 목록 조회",
            description = "같은 기업 재직 직원이 낸 결과지를 검진 건마다 최신 1장씩 검수 상태와 함께 페이지 단위로 조회합니다.")
    @GetMapping
    public DataResponse<ExamSubmissionPageResponse> getExamSubmissions(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Parameter(description = "검진 연도. 없으면 올해", example = "2026")
            @RequestParam(required = false) Integer examYear,
            @Parameter(description = "검진 종류. 없으면 전체", example = "REGULAR")
            @RequestParam(required = false) ExamType examType,
            @Parameter(description = "결과지 상태. 없으면 전체", example = "PENDING_REVIEW")
            @RequestParam(required = false) ReviewStatus reviewStatus,
            @Parameter(description = "true면 추출 확인 필요 건만", example = "true")
            @RequestParam(required = false) Boolean needsCheck,
            @Parameter(description = "이름 또는 사번", example = "홍길동")
            @RequestParam(required = false) String keyword,
            @Parameter(description = "페이지 번호(0부터 시작)", example = "0")
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.") int page,
            @Parameter(description = "한 페이지 건수(1~100)", example = "10")
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "한 페이지 건수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "한 페이지 건수는 100 이하여야 합니다.") int size,
            @Parameter(description = "정렬. submittedAt 또는 employeeName 뒤에 ,asc 또는 ,desc", example = "submittedAt,desc")
            @RequestParam(defaultValue = "submittedAt,desc")
            @Pattern(regexp = "^(submittedAt|employeeName)(,(asc|desc))?$",
                    message = "정렬 값을 확인해 주세요.") String sort
    ) {
        var condition = new ExamSubmissionService.ListCondition(
                examYear, examType, reviewStatus, needsCheck, keyword, page, size, sort);
        return DataResponse.of(examSubmissionService.list(principal, condition));
    }

    @Operation(summary = "검진 결과 상세 조회",
            description = "결과지 한 장의 검사 수치, 공식 판정, 종합 소견, 검수 이력을 조회하고 열람 기록을 남깁니다.")
    @ApiResponse(responseCode = "404", description = "없는 결과지이거나 다른 기업·퇴사 직원의 결과지 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{submissionId}")
    public DataResponse<ExamSubmissionDetailResponse> getExamSubmission(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long submissionId,
            HttpServletRequest request
    ) {
        return DataResponse.of(examSubmissionService.getDetail(principal, submissionId, request.getRemoteAddr()));
    }

    @Operation(summary = "원본 PDF 보기·내려받기",
            description = "결과지 원본 PDF를 화면에서 보거나 파일로 내려받고 열람 기록을 남깁니다.")
    @ApiResponse(responseCode = "404", description = "없는 결과지이거나 다른 기업·퇴사 직원의 결과지 (RESOURCE_NOT_FOUND)")
    @GetMapping("/{submissionId}/pdf")
    public ResponseEntity<Resource> getPdf(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long submissionId,
            @Parameter(description = "true면 내려받기, false면 화면에서 보기", example = "false")
            @RequestParam(defaultValue = "false") boolean download,
            HttpServletRequest request
    ) {
        ExamSubmissionService.PdfFile pdf =
                examSubmissionService.getPdf(principal, submissionId, download, request.getRemoteAddr());
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(pdf.filename(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .cacheControl(CacheControl.noStore())   // 건강정보라 브라우저·프록시에 저장하지 않는다.
                .body(pdf.resource());
    }

    @Operation(summary = "결과지 승인·반려·승인 취소",
            description = "결과지에 승인, 반려, 승인 취소 중 하나를 검수 이력으로 추가하고, 반려하면 임직원에게 알림을 보냅니다.")
    @ApiResponse(responseCode = "403", description = "다른 보건 담당자가 있는데 본인 건을 처리함 (FORBIDDEN)")
    @ApiResponse(responseCode = "404", description = "없는 결과지이거나 다른 기업·퇴사 직원의 결과지 (RESOURCE_NOT_FOUND)")
    @ApiResponse(responseCode = "409",
            description = "최신 결과지가 아님, 현재 상태에서 할 수 없는 처리, 검진일·판정이 비었는데 입력 없이 승인, 사후관리 지정 후 승인 취소 (INVALID_STATE)")
    @PostMapping("/{submissionId}/reviews")
    public ResponseEntity<DataResponse<ExamSubmissionReviewResponse>> createReview(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable Long submissionId,
            @Valid @RequestBody ExamSubmissionReviewRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DataResponse.of(reviewService.review(principal, submissionId, request)));
    }
}
