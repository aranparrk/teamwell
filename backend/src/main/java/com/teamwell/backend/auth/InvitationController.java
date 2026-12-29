package com.teamwell.backend.auth;

import io.swagger.v3.oas.annotations.Operation;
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
 * 최초 인사 담당자 초대 확인 API(AUTH 명세). 로그인 없이 부른다.
 */
@Tag(name = "AUTH 초대 확인 API", description = "최초 담당자 초대 링크 확인")
@Validated
@RestController
@RequestMapping("/api/v1/auth/invitations")
@RequiredArgsConstructor
public class InvitationController {

    private final InvitationService invitationService;

    @Operation(summary = "최초 담당자 초대 링크 확인",
            description = "초대 링크를 쓸 수 있는지 확인하고, 쓸 수 있으면 가입 증표와 더 입력할 명부 칸을 줍니다.")
    @PostMapping("/verify")
    public ResponseEntity<DataResponse<InvitationVerifyResponse>> verify(
            @Valid @RequestBody InvitationVerifyRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())   // 증표가 든 응답은 브라우저·프록시에 저장하지 않는다(AUTH 명세 1.2).
                .body(DataResponse.of(invitationService.verify(request)));
    }
}
