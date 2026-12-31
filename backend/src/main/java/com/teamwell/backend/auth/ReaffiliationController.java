package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 기존 계정 재소속 API(AUTH 명세 015·016). 소속이 없어 로그인할 수 없는 사람이 로그인 없이 부른다.
 */
@Tag(name = "AUTH 재소속 API", description = "기존 계정 본인 확인, 새 소속 연결")
@Validated
@RestController
@RequestMapping("/api/v1/auth/reaffiliations")
@RequiredArgsConstructor
public class ReaffiliationController {

    private final ReaffiliationService reaffiliationService;
    private final RefreshCookieProvider refreshCookieProvider;

    @Operation(summary = "재소속용 본인 확인",
            description = "이메일과 비밀번호로 소속이 없는 기존 계정의 주인인지 확인하고, 새 소속 연결에만 쓰는 증표를 줍니다.")
    @ApiResponse(responseCode = "409", description = "이전 회사 소속이 남아 있음 (INVALID_STATE)")
    @ApiResponse(responseCode = "429", description = "여러 번 틀려서 잠시 잠긴 이메일 (RATE_LIMITED)")
    @PostMapping("/identity")
    public ResponseEntity<DataResponse<ReaffiliationIdentityResponse>> verifyIdentity(
            @Valid @RequestBody ReaffiliationIdentityRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(DataResponse.of(reaffiliationService.verifyIdentity(request)));
    }

    @Operation(summary = "새 소속 연결",
            description = "본인 확인을 마친 기존 계정을 새 회사 명부에 연결하고, 최초 인사 담당자는 바로 로그인시킵니다.")
    @ApiResponse(responseCode = "409",
            description = "이전 회사 소속이 남아 있거나 연결할 수 없는 명부 상태 (INVALID_STATE), "
                    + "새 명부에 이미 다른 계정이 연결됨 (DUPLICATE_RESOURCE)")
    @PostMapping
    public ResponseEntity<DataResponse<ReaffiliationResponse>> reaffiliate(
            @Parameter(description = "CSRF 방어용 고정 헤더. 값은 1", example = "1")
            @RequestHeader(name = AuthController.CSRF_HEADER, required = false) String csrfHeader,
            @Valid @RequestBody ReaffiliationRequest request
    ) {
        AuthController.requireCsrfHeader(csrfHeader);
        ReaffiliationService.ReaffiliationResult result = reaffiliationService.reaffiliate(request);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        if (result.login() != null) {
            response.header(HttpHeaders.SET_COOKIE, refreshCookieProvider.create(result.login()).toString());
        }
        return response.body(DataResponse.of(result.response()));
    }
}
