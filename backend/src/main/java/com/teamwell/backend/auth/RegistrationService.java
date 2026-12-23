package com.teamwell.backend.auth;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountTermConsent;
import com.teamwell.backend.account.AccountTermConsentRepository;
import com.teamwell.backend.account.AuthVerification;
import com.teamwell.backend.account.AuthVerificationRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 회원가입(API-AUTH-013). 문자 인증을 마친 명부에 계정을 하나 만든다.
 */
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private static final String PASSWORD_MISMATCH_MESSAGE = "비밀번호가 서로 다릅니다.";
    private static final String INVALID_CONSENT_MESSAGE = "약관 동의 내용을 확인해 주세요.";
    private static final String TERMS_CHANGED_MESSAGE = "약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요.";
    private static final String REQUIRED_TERM_MESSAGE = "필수 약관에 모두 동의해 주세요.";
    private static final String NOT_ALLOWED_MESSAGE = "가입할 수 없는 상태입니다. 인사 담당자에게 문의해 주세요.";
    private static final String ALREADY_REGISTERED_MESSAGE = "이미 가입한 임직원입니다. 로그인해 주세요.";
    private static final String DUPLICATE_EMAIL_MESSAGE = "이미 사용 중인 이메일입니다.";

    private final SignupTokenProvider signupTokenProvider;
    private final TermCatalog termCatalog;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final AuthVerificationRepository verificationRepository;
    private final AccountTermConsentRepository consentRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * 계정 생성, 약관 동의 기록, 인증 사용 처리를 한 번에 저장한다. 하나라도 실패하면 모두 되돌린다.
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 비밀번호 확인 불일치, 필수 약관 미동의, 없는 약관,
     *                           401 AUTH_REQUIRED: 가입 증표가 만료·위조·이미 사용됨, 인증 뒤 명부 번호가 바뀜,
     *                           409 DUPLICATE_RESOURCE: 이미 가입한 임직원, 이미 쓰는 이메일,
     *                           409 INVALID_STATE: 약관이 바뀜, 퇴사했거나 명부 정보가 비어 있음
     */
    @Transactional
    public RegistrationResponse register(RegistrationRequest request) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PASSWORD_MISMATCH_MESSAGE);
        }
        checkConsents(request.consents());

        SignupTokenProvider.VerifiedToken token = signupTokenProvider.parse(request.signupToken());
        // 명부 행을 잠가 같은 사람의 가입 요청을 한 번에 하나씩 처리한다. 다른 조회보다 먼저 해야 최신 값을 읽는다.
        Employee employee = employeeRepository.findByIdForUpdate(token.employeeId())
                .orElseThrow(this::invalidToken);
        AuthVerification verification = verificationRepository.findById(token.verificationId())
                .filter(found -> found.isUsableForSignup(employee))
                .orElseThrow(this::invalidToken);
        if (!employee.isActive() || !employee.isProfileComplete()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, NOT_ALLOWED_MESSAGE);
        }
        if (accountRepository.existsByEmployeeId(employee.getId())) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, ALREADY_REGISTERED_MESSAGE);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        Account account = saveAccount(employee, request);
        consentRepository.saveAll(request.consents().stream()
                .map(consent -> AccountTermConsent.create(
                        account.getId(), consent.termCode(), consent.termVersion(), now))
                .toList());
        verification.markUsed(now);

        return new RegistrationResponse(account.getId(), account.getRole(), RegistrationType.EMPLOYEE, true);
    }

    /** 보낸 동의가 모두 지금 약관과 맞고, 필수 약관이 빠지지 않았는지 확인한다. */
    private void checkConsents(List<RegistrationRequest.TermConsent> consents) {
        Map<String, String> agreedVersions = new HashMap<>();
        for (RegistrationRequest.TermConsent consent : consents) {
            if (agreedVersions.put(consent.termCode(), consent.termVersion()) != null) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, INVALID_CONSENT_MESSAGE);
            }
        }
        for (TermCatalog.Term term : termCatalog.getTerms()) {
            String agreedVersion = agreedVersions.remove(term.code());
            if (agreedVersion == null) {
                if (term.required()) {
                    throw new BusinessException(ErrorCode.VALIDATION_FAILED, REQUIRED_TERM_MESSAGE);
                }
            } else if (!agreedVersion.equals(term.version())) {
                // TODO(#57): 팀이 TERMS_CHANGED 코드를 합의하면 바꾼다.
                throw new BusinessException(ErrorCode.INVALID_STATE, TERMS_CHANGED_MESSAGE);
            }
        }
        // 지금 약관에 있는 것을 모두 뺐으므로, 남아 있으면 없는 약관에 동의한 것이다.
        if (!agreedVersions.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, INVALID_CONSENT_MESSAGE);
        }
    }

    private Account saveAccount(Employee employee, RegistrationRequest request) {
        // 로그인할 때와 같은 방식으로 맞춰야 가입한 이메일로 로그인할 수 있다.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (accountRepository.findByEmail(email).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, DUPLICATE_EMAIL_MESSAGE);
        }
        try {
            return accountRepository.saveAndFlush(
                    Account.createEmployee(employee, email, passwordEncoder.encode(request.password())));
        } catch (DataIntegrityViolationException e) {
            // 위 확인과 저장 사이에 다른 사람이 같은 이메일로 먼저 가입하면 DB의 UNIQUE가 막는다.
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, DUPLICATE_EMAIL_MESSAGE);
        }
    }

    private BusinessException invalidToken() {
        return new BusinessException(ErrorCode.AUTH_REQUIRED, SignupTokenProvider.INVALID_TOKEN_MESSAGE);
    }
}
