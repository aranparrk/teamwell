package com.teamwell.backend.dev;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발용 토큰 API. local 프로필에서만 등록된다. 배포 서버에는 이 주소가 없다.
 */
@Tag(name = "개발용 토큰 API", description = "시드 계정 토큰 발급(local 전용)")
@Validated
@RestController
@Profile("local")
@RequestMapping("/api/v1/dev/tokens")
public class DevTokenController {

    private final DevTokenService devTokenService;

    public DevTokenController(DevTokenService devTokenService) {
        this.devTokenService = devTokenService;
    }

    @Operation(summary = "개발용 토큰 발급", description = "시드 계정 이메일을 받아 비밀번호 없이 Access Token을 발급합니다.")
    @ApiResponse(responseCode = "404", description = "RESOURCE_NOT_FOUND: 해당 이메일의 계정이 없음")
    @PostMapping
    public DevTokenResponse issue(@Valid @RequestBody DevTokenRequest request) {
        return devTokenService.issue(request);
    }
}
