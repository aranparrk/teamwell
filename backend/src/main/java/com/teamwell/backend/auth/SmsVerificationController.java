package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * 임직원 가입 문자 인증 API(AUTH 명세). 로그인 없이 소속 확인 증표로 부른다.
 */
@Tag(name = "AUTH 문자 인증 API", description = "가입 인증번호 발송·재발송, 가입 인증번호 확인")
@Validated
@RestController
@RequestMapping("/api/v1/auth/sms-verifications")
@RequiredArgsConstructor
public class SmsVerificationController {

    private final SmsVerificationService smsVerificationService;

    @Operation(summary = "가입 인증번호 발송·재발송",
            description = "소속 확인 증표를 검사하고 명부에 등록된 휴대전화로 인증번호를 보냅니다.")
    @ApiResponse(responseCode = "429",
            description = "재발송 대기 시간 전, 인증번호를 너무 많이 틀림, 발송 횟수 초과 (RATE_LIMITED)")
    @ApiResponse(responseCode = "503", description = "문자를 보내지 못함 (SERVICE_UNAVAILABLE)")
    @PostMapping
    public ResponseEntity<DataResponse<SmsVerificationResponse>> send(
            @Valid @RequestBody SmsVerificationRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())   // 증표가 든 응답은 브라우저·프록시에 저장하지 않는다(AUTH 명세 1.2).
                .body(DataResponse.of(smsVerificationService.send(request.affiliationToken())));
    }

    @Operation(summary = "가입 인증번호 확인",
            description = "문자로 받은 인증번호를 확인하고 가입을 마칠 때 쓰는 증표를 줍니다.")
    @ApiResponse(responseCode = "429", description = "인증번호를 너무 많이 틀림 (RATE_LIMITED)")
    @PostMapping("/confirm")
    public ResponseEntity<DataResponse<SmsVerificationConfirmResponse>> confirm(
            @Valid @RequestBody SmsVerificationConfirmRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(DataResponse.of(smsVerificationService.confirm(request)));
    }
}
