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
 * 비밀번호 재설정 API(AUTH 명세). 비밀번호를 잊은 사람이 로그인 없이 부른다.
 */
@Tag(name = "AUTH 비밀번호 재설정 API", description = "재설정 인증번호 발송, 재발송, 새 비밀번호로 변경")
@Validated
@RestController
@RequestMapping("/api/v1/auth/password-resets")
@RequiredArgsConstructor
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    @Operation(summary = "비밀번호 재설정 요청",
            description = "이메일로 계정을 찾아 명부 휴대전화로 인증번호를 보내고, 계정이 없어도 같은 응답을 줍니다.")
    @ApiResponse(responseCode = "429", description = "같은 이메일이나 IP의 요청이 너무 많음 (RATE_LIMITED)")
    @PostMapping
    public ResponseEntity<DataResponse<PasswordResetResponse>> request(
            @Valid @RequestBody PasswordResetRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())   // 증표가 든 응답은 브라우저·프록시에 저장하지 않는다(AUTH 명세 1.2).
                .body(DataResponse.of(passwordResetService.request(request, clientIp(httpRequest))));
    }

    @Operation(summary = "비밀번호 재설정 인증번호 재발송",
            description = "재설정 증표로 인증번호를 새로 보내고, 증표가 유효하지 않아도 같은 응답을 줍니다.")
    @ApiResponse(responseCode = "429", description = "재발송 대기 시간 전, 재발송 횟수 초과 (RATE_LIMITED)")
    @PostMapping("/resend")
    public ResponseEntity<DataResponse<PasswordResetResendResponse>> resend(
            @Valid @RequestBody PasswordResetResendRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(DataResponse.of(passwordResetService.resend(request.resetToken(), clientIp(httpRequest))));
    }

    @Operation(summary = "비밀번호 재설정 완료",
            description = "인증번호가 맞으면 새 비밀번호로 바꾸고 그 계정의 모든 로그인을 끊습니다.")
    @ApiResponse(responseCode = "429", description = "인증번호를 너무 많이 틀림 (RATE_LIMITED)")
    @PostMapping("/complete")
    public ResponseEntity<Void> complete(
            @Valid @RequestBody PasswordResetCompleteRequest request,
            HttpServletRequest httpRequest
    ) {
        passwordResetService.complete(request, clientIp(httpRequest));
        return ResponseEntity.noContent().build();
    }

    private static String clientIp(HttpServletRequest httpRequest) {
        // TODO(#59): 배포에서 nginx를 거치면 모두 nginx IP로 보인다. 배포 설정에서 실제 IP를 넘겨받게 한다.
        return httpRequest.getRemoteAddr();
    }
}
