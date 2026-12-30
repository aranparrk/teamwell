package com.teamwell.backend.account;

import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountRoleService {

    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;

    public AccountRoleService(AccountRepository accountRepository, AuthSessionRepository authSessionRepository) {
        this.accountRepository = accountRepository;
        this.authSessionRepository = authSessionRepository;
    }

    @Transactional
    public AccountRoleChangeResponse changeRole(AuthenticatedAccount principal, Long accountId, AccountRole newRole) {
        if (newRole == AccountRole.OPERATOR) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "운영자 권한은 지정할 수 없습니다.");
        }
        Account actor = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee actorEmployee = actor.getEmployee();
        if (actor.getRole() != AccountRole.COMPANY_ADMIN || actorEmployee == null || !actorEmployee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Long companyId = actorEmployee.getCompany().getId();

        // 같은 회사의 인사 담당자 행을 공통 잠금점으로 사용해 마지막 담당자 검사를 직렬화합니다.
        List<Account> companyAdmins = accountRepository.lockCompanyAdmins(companyId);
        if (companyAdmins.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN);
        Account target = accountRepository.findByIdForRoleChange(accountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        Employee targetEmployee = target.getEmployee();
        if (targetEmployee == null || !targetEmployee.isActive()
                || !targetEmployee.getCompany().getId().equals(companyId)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        if (target.getRole() == AccountRole.COMPANY_ADMIN && newRole != AccountRole.COMPANY_ADMIN
                && companyAdmins.size() <= 1) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "마지막 인사 담당자의 권한은 변경할 수 없습니다.");
        }
        target.changeRole(newRole);
        authSessionRepository.revokeAllByAccountId(target.getId(), LocalDateTime.now(ZoneOffset.UTC));
        return new AccountRoleChangeResponse(target.getId(), targetEmployee.getId(), target.getRole());
    }

    /** 마지막 인사 담당자가 같은 기업의 일반 임직원에게 권한을 넘기고 본인 세션을 종료한다(API-CORP-011). */
    @Transactional
    public AccountAdminTransferResponse transferCompanyAdmin(AuthenticatedAccount principal, Long successorAccountId) {
        Account actor = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee actorEmployee = actor.getEmployee();
        if (principal.role() != AccountRole.COMPANY_ADMIN || actor.getRole() != AccountRole.COMPANY_ADMIN
                || actor.getDisabledAt() != null || actorEmployee == null || !actorEmployee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Long companyId = actorEmployee.getCompany().getId();

        // 같은 기업의 현재 인사 담당자 행을 잠금점으로 삼아 동시 이관 중 하나만 성공하게 한다.
        List<Account> companyAdmins = accountRepository.lockActiveCompanyAdmins(companyId);
        if (companyAdmins.size() != 1 || !companyAdmins.get(0).getId().equals(actor.getId())) {
            throw new BusinessException(ErrorCode.INVALID_STATE, "마지막 인사 담당자만 권한을 이관할 수 있습니다.");
        }

        Account successor = accountRepository.findByIdForRoleChange(successorAccountId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        Employee successorEmployee = successor.getEmployee();
        if (successorEmployee == null || !successorEmployee.getCompany().getId().equals(companyId)) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        if (successor.getId().equals(actor.getId()) || successor.getDisabledAt() != null
                || !successorEmployee.isActive() || successor.getRole() != AccountRole.EMPLOYEE) {
            throw new BusinessException(ErrorCode.INVALID_STATE,
                    "활성 상태의 같은 기업 임직원에게만 인사 담당자 권한을 이관할 수 있습니다.");
        }

        successor.changeRole(AccountRole.COMPANY_ADMIN);
        actor.changeRole(AccountRole.EMPLOYEE);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        authSessionRepository.revokeAllByAccountId(successor.getId(), now);
        authSessionRepository.revokeAllByAccountId(actor.getId(), now);

        return new AccountAdminTransferResponse(actor.getId(), successor.getId(),
                AccountRole.EMPLOYEE, AccountRole.COMPANY_ADMIN);
    }
}
