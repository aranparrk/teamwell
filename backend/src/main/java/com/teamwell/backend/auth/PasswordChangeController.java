package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인한 본인의 비밀번호 변경 API(AUTH 명세). 비밀번호를 잊었을 때는 PasswordResetController를 쓴다.
 */
@Tag(name = "AUTH 비밀번호 변경 API", description = "로그인 상태 비밀번호 변경")
@Validated
@RestController
@RequestMapping("/api/v1/accounts/me/password")
@RequiredArgsConstructor
public class PasswordChangeController {

    private final PasswordChangeService passwordChangeService;

    @Operation(summary = "로그인 상태 비밀번호 변경",
            description = "현재 비밀번호를 확인한 뒤 새 비밀번호로 바꾸고, 지금 로그인만 남기고 다른 기기의 로그인을 끊습니다.")
    @ApiResponse(responseCode = "409", description = "비밀번호가 없는 Google 전용 계정 (INVALID_STATE)")
    @ApiResponse(responseCode = "429", description = "현재 비밀번호를 여러 번 틀려서 잠시 잠김 (RATE_LIMITED)")
    @PatchMapping
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @Valid @RequestBody PasswordChangeRequest request
    ) {
        passwordChangeService.changePassword(principal, request);
        return ResponseEntity.noContent().build();
    }
}
