
package com.teamwell.backend.company;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private final AccountRepository accountRepository;

    public CompanyService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional(readOnly = true)
    public CompanyMeResponse getMyCompany(AuthenticatedAccount account) {

        Account loginAccount = accountRepository.findById(account.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));

        if (loginAccount.getRole() != AccountRole.COMPANY_ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        Employee employee = loginAccount.getEmployee();

        if (employee == null || !employee.isActive()) {
            return new CompanyMeResponse(null, null, null);
        }

        Company company = employee.getCompany();

        return new CompanyMeResponse(
                company.getId(),
                company.getCompanyCode(),
                company.getName()
        );
    }
}
