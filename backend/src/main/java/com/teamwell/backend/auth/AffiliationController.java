package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 가입 전 소속 확인 API(AUTH 명세). 로그인 없이 부른다.
 */
@Tag(name = "AUTH 소속 확인 API", description = "기업코드·사번 소속 확인")
@Validated
@RestController
@RequestMapping("/api/v1/auth/affiliations")
@RequiredArgsConstructor
public class AffiliationController {

    private final AffiliationService affiliationService;

    @Operation(summary = "기업코드·사번 소속 확인",
            description = "명부에서 가입할 수 있는 임직원을 찾아 소속 확인 증표와 등록된 휴대전화 끝 4자리를 줍니다.")
    @ApiResponse(responseCode = "404",
            description = "기업코드·사번이 맞지 않거나 가입할 수 없는 명부 (RESOURCE_NOT_FOUND, 이유는 구분하지 않음)")
    @ApiResponse(responseCode = "429", description = "같은 IP에서 너무 많이 틀림 (RATE_LIMITED)")
    @PostMapping("/verify")
    public ResponseEntity<DataResponse<AffiliationVerifyResponse>> verify(
            @Valid @RequestBody AffiliationVerifyRequest request,
            HttpServletRequest httpRequest
    ) {
        // TODO(#57): 배포에서 nginx를 거치면 모두 nginx IP로 보인다. 배포 설정에서 실제 IP를 넘겨받게 한다.
        String clientIp = httpRequest.getRemoteAddr();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())   // 증표가 든 응답은 브라우저·프록시에 저장하지 않는다(AUTH 명세 1.2).
                .body(DataResponse.of(affiliationService.verify(request, clientIp)));
    }
}
