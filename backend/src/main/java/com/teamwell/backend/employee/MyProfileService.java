package com.teamwell.backend.employee;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.AuthenticatedAccount;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 본인의 명부 정보 조회(API-EMP-015). 수정은 인사 담당자가 한다(EmployeeService).
 * 누구의 명부인지는 요청 값이 아니라 로그인한 계정으로 정한다(BE-23).
 */
@Service
public class MyProfileService {

    private final AccountRepository accountRepository;

    public MyProfileService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /**
     * 역할은 보지 않는다. 인사·보건 담당자도 소속 임직원으로서 본인 명부를 본다.
     *
     * @throws BusinessException AUTH_REQUIRED, FORBIDDEN(현재 소속 없음. 운영자 포함)
     */
    @Transactional(readOnly = true)
    public MyProfileResponse getMyProfile(AuthenticatedAccount principal) {
        Account account = accountRepository.findById(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Employee employee = account.getEmployee();
        if (employee == null || !employee.isActive()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return MyProfileResponse.from(employee);
    }
}
