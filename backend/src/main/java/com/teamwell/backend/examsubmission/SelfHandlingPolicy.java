package com.teamwell.backend.examsubmission;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * 보건 담당자가 본인 건(자기 결과지·사후관리)을 직접 처리해도 되는지 판단한다(이슈 #203).
 * 같은 기업에 일할 수 있는 다른 보건 담당자가 있으면 막고, 혼자면 허용한다.
 * 퇴사·역할 변경이 바로 반영되도록 담당자 수는 저장해 두지 않고 요청마다 다시 확인한다.
 */
@Component
public class SelfHandlingPolicy {

    private final AccountRepository accountRepository;

    public SelfHandlingPolicy(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /** 이 직원의 건을 로그인한 담당자가 처리할 수 없으면 true. 남의 건이면 항상 false다. */
    public boolean isBlocked(ExamSubmissionService.Viewer viewer, Long ownerEmployeeId) {
        return viewer.employeeId().equals(ownerEmployeeId)
                && accountRepository.existsOtherHealthManager(viewer.companyId(), viewer.accountId());
    }

    /**
     * @throws BusinessException FORBIDDEN: 본인 건인데 다른 보건 담당자가 있음
     */
    public void requireAllowed(ExamSubmissionService.Viewer viewer, Long ownerEmployeeId) {
        if (isBlocked(viewer, ownerEmployeeId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "다른 보건 담당자가 있어 본인 건은 직접 처리할 수 없습니다.");
        }
    }
}
