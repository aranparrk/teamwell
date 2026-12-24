package com.teamwell.backend.ops;

import java.time.LocalDateTime;
import java.util.Objects;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 최초 담당자 가입 완료 후 기업코드 발급(API-OPS-011).
 * 공개 API가 아니며 AUTH 가입 서비스가 가입 트랜잭션 안에서 직접 호출한다.
 */
@Service
@RequiredArgsConstructor
public class CompanyCodeService {

    private static final int MAX_ATTEMPTS = 5;

    private final CompanyRepository companyRepository;
    private final AccountRepository accountRepository;
    private final CompanyInvitationRepository invitationRepository;
    private final CompanyCodeGenerator codeGenerator;
    private final EntityManager entityManager;

    /**
     * 기업코드를 발급한다. 이미 있으면 기존 코드를 돌려준다.
     * 호출 전에 계정 생성(COMPANY_ADMIN, 명부 연결)과 초대의 used_at 기록이 끝나 있어야 한다.
     * 예외가 나면 호출한 가입 트랜잭션 전체가 롤백된다.
     *
     * @param completedAt 회원가입 완료 시각(UTC). 발급 시각 칸이 없어 결과의 issuedAt으로 그대로 돌려준다.
     * @throws BusinessException 404 RESOURCE_NOT_FOUND: 없는 기업,
     *                           409 INVALID_STATE: 최초 담당자가 아니거나 가입이 끝나지 않음
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public CompanyCodeIssueResult issueCompanyCode(Long companyId, Long accountId, LocalDateTime completedAt) {
        Objects.requireNonNull(completedAt, "가입 완료 시각은 필수입니다.");

        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
        // 같은 기업의 동시 발급을 막고, 잠근 시점의 최신 값을 다시 읽는다.
        entityManager.refresh(company, LockModeType.PESSIMISTIC_WRITE);

        requireRegisteredFirstAdmin(companyId, accountId);

        if (company.getCompanyCode() != null) {
            return new CompanyCodeIssueResult(companyId, company.getCompanyCode(), completedAt);
        }

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String code = codeGenerator.generate();
            // 0건이면 다른 기업이 쓰는 코드라는 뜻이므로 새 코드로 다시 시도한다.
            if (companyRepository.assignCompanyCode(companyId, code) == 1) {
                entityManager.refresh(company);
                return new CompanyCodeIssueResult(companyId, code, completedAt);
            }
        }
        throw new IllegalStateException("기업코드 발급에 실패했습니다.");
    }

    private void requireRegisteredFirstAdmin(Long companyId, Long accountId) {
        Employee employee = accountRepository.findById(accountId)
                .filter(account -> account.getRole() == AccountRole.COMPANY_ADMIN)
                .map(Account::getEmployee)
                .filter(found -> found.getCompany().getId().equals(companyId))
                .orElseThrow(this::notFirstAdmin);

        boolean invited = invitationRepository.findFirstAdminEmployeeId(companyId)
                .filter(employee.getId()::equals)
                .isPresent();
        boolean accepted = invitationRepository.findByEmployeeIdOrderByIdAsc(employee.getId()).stream()
                .anyMatch(invitation -> invitation.getUsedAt() != null && invitation.getRevokedAt() == null);
        if (!invited || !accepted) {
            throw notFirstAdmin();
        }
    }

    private BusinessException notFirstAdmin() {
        return new BusinessException(ErrorCode.INVALID_STATE, "최초 담당자의 가입이 완료되지 않았습니다.");
    }
}
