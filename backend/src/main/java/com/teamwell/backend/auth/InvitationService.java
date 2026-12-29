package com.teamwell.backend.auth;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.ops.CompanyInvitation;
import com.teamwell.backend.ops.CompanyInvitationRepository;
import com.teamwell.backend.ops.InvitationTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 최초 인사 담당자 초대 링크 확인(API-AUTH-008).
 */
@Service
@RequiredArgsConstructor
public class InvitationService {

    private final InvitationTokenProvider invitationTokenProvider;
    private final CompanyInvitationRepository invitationRepository;
    private final AccountRepository accountRepository;
    private final SignupTokenProvider signupTokenProvider;

    /**
     * 초대 링크의 상태를 확인한다. 확인만 하고 사용 처리는 하지 않으므로 같은 링크를 다시 열어도 된다.
     * 쓸 수 없는 링크도 오류가 아니라 상태로 알려 준다.
     */
    @Transactional(readOnly = true)
    public InvitationVerifyResponse verify(InvitationVerifyRequest request) {
        // DB에는 토큰 원문이 없으므로, 받은 토큰을 같은 방식으로 해시해서 찾는다.
        byte[] tokenHash = invitationTokenProvider.hashToken(request.invitationToken());
        CompanyInvitation invitation = invitationRepository.findByTokenHash(tokenHash).orElse(null);

        InvitationStatus status = findStatus(invitation);
        if (status != InvitationStatus.VALID) {
            return InvitationVerifyResponse.unusable(status);
        }

        Employee employee = invitation.getEmployee();
        SignupTokenProvider.IssuedToken issued = signupTokenProvider.createToken(invitation);
        return new InvitationVerifyResponse(
                status,
                issued.expiresAt(),
                issued.token(),
                RegistrationType.FIRST_COMPANY_ADMIN,
                employee.getEmployeeNo(),
                employee.getName(),
                employee.getCompany().getName(),
                maskEmail(invitation.getEmail()),
                employee.findMissingProfileFields());
    }

    private InvitationStatus findStatus(CompanyInvitation invitation) {
        if (invitation == null) {
            return InvitationStatus.INVALID;
        }
        if (invitation.getUsedAt() != null) {
            return InvitationStatus.USED;
        }
        if (invitation.getRevokedAt() != null) {
            return InvitationStatus.REVOKED;
        }
        if (invitation.isExpiredAt(LocalDateTime.now(ZoneOffset.UTC))) {
            return InvitationStatus.EXPIRED;
        }
        Employee employee = invitation.getEmployee();
        if (!employee.isActive() || accountRepository.existsByEmployeeId(employee.getId())) {
            return InvitationStatus.INVALID;
        }
        return InvitationStatus.VALID;
    }

    /** 첫 글자와 @ 뒤만 남긴다. 예: hong@example.com → h***@example.com */
    private String maskEmail(String email) {
        return email.charAt(0) + "***" + email.substring(email.indexOf('@'));
    }
}
