package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.company.CompanyRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입 전 소속 확인(API-AUTH-009). 기업코드와 사번으로 명부에서 가입할 수 있는 임직원을 찾는다.
 */
@Service
@RequiredArgsConstructor
public class AffiliationService {

    /** 무엇이 틀렸는지 알려 주면 재직 여부가 드러나므로 모든 실패에 같은 문구를 쓴다. */
    private static final String NOT_FOUND_MESSAGE = "기업코드 또는 사번을 확인해 주세요.";
    private static final int PHONE_VISIBLE_LENGTH = 4;

    private final CompanyRepository companyRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final AffiliationTokenProvider affiliationTokenProvider;
    private final AffiliationAttemptLimiter attemptLimiter;

    /**
     * 가입할 수 있는 임직원이면 소속 확인 증표와 명부 휴대전화 끝 4자리를 준다. 문자는 보내지 않는다.
     *
     * @param clientIp 실패 횟수를 셀 요청자 IP
     * @throws BusinessException 429 RATE_LIMITED: 같은 IP에서 너무 많이 틀림,
     *                           404 RESOURCE_NOT_FOUND: 없는 기업코드·사번, 퇴사, 명부 필수 정보 누락, 이미 가입(구분하지 않음)
     */
    @Transactional(readOnly = true)
    public AffiliationVerifyResponse verify(AffiliationVerifyRequest request, String clientIp) {
        attemptLimiter.start(clientIp);
        Employee employee = findSignupTarget(request);
        AffiliationTokenProvider.IssuedToken issued = affiliationTokenProvider.createToken(employee);
        attemptLimiter.succeed(clientIp);
        return new AffiliationVerifyResponse(issued.token(), lastDigits(employee.getPhoneNumber()), issued.expiresAt());
    }

    private Employee findSignupTarget(AffiliationVerifyRequest request) {
        return companyRepository.findByCompanyCode(request.companyCode().trim())
                .flatMap(company -> employeeRepository.findByCompanyIdAndEmployeeNoAndEndedAtIsNull(
                        company.getId(), request.employeeNo().trim()))
                .filter(Employee::isProfileComplete)
                .filter(employee -> !accountRepository.existsByEmployeeId(employee.getId()))
                // TODO(#57): 팀이 AFFILIATION_NOT_FOUND 코드를 합의하면 바꾼다.
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE));
    }

    private String lastDigits(String phoneNumber) {
        return phoneNumber.substring(Math.max(0, phoneNumber.length() - PHONE_VISIBLE_LENGTH));
    }
}
