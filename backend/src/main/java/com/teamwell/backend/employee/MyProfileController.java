package com.teamwell.backend.employee;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.auth.DataResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 임직원 본인의 명부 정보 API(API-EMP-015). 현재 소속이 있는 계정이면 역할과 상관없이 본인 것만 본다.
 */
@Tag(name = "내 명부 정보 API", description = "내 명부 정보 조회")
@Validated
@RestController
@RequestMapping("/api/v1/employees/me/profile")
public class MyProfileController {

    private final MyProfileService myProfileService;

    public MyProfileController(MyProfileService myProfileService) {
        this.myProfileService = myProfileService;
    }

    @Operation(summary = "내 명부 정보 조회",
            description = "본인의 사번, 사내 이메일, 생년월일, 성별, 부서, 직급, 입사일을 조회합니다. "
                    + "이름·이메일·휴대전화·기업 이름은 내 정보 조회(/api/v1/auth/me)가 줍니다.")
    @GetMapping
    public DataResponse<MyProfileResponse> getMyProfile(@AuthenticationPrincipal AuthenticatedAccount principal) {
        return DataResponse.of(myProfileService.getMyProfile(principal));
    }
}
