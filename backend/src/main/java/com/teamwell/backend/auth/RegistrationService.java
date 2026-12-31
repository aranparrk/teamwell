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
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.account.AccountTermConsent;
import com.teamwell.backend.account.AccountTermConsentRepository;
import com.teamwell.backend.account.AuthVerification;
import com.teamwell.backend.account.AuthVerificationRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.ops.CompanyCodeService;
import com.teamwell.backend.ops.CompanyInvitation;
import com.teamwell.backend.ops.CompanyInvitationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원가입(API-AUTH-013, Google은 014). 문자 인증을 마친 임직원과 초대 링크를 확인한 최초 인사 담당자의 계정을 만든다.
 */
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private static final String PASSWORD_MISMATCH_MESSAGE = "비밀번호가 서로 다릅니다.";
    private static final String INVALID_CONSENT_MESSAGE = "약관 동의 내용을 확인해 주세요.";
    private static final String TERMS_CHANGED_MESSAGE = "약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요.";
    private static final String REQUIRED_TERM_MESSAGE = "필수 약관에 모두 동의해 주세요.";
    private static final String NOT_ALLOWED_MESSAGE = "가입할 수 없는 상태입니다. 인사 담당자에게 문의해 주세요.";
    private static final String PROFILE_NOT_ALLOWED_MESSAGE = "명부 정보는 인사 담당자만 바꿀 수 있습니다.";
    private static final String PROFILE_REQUIRED_MESSAGE = "명부 정보를 모두 입력해 주세요.";
    private static final String INVALID_INVITATION_MESSAGE =
            "초대 링크를 더 이상 쓸 수 없습니다. 운영자에게 초대 메일 재발송을 요청해 주세요.";
    private static final String ALREADY_REGISTERED_MESSAGE = "이미 가입한 임직원입니다. 로그인해 주세요.";
    private static final String DUPLICATE_EMAIL_MESSAGE = "이미 사용 중인 이메일입니다.";
    private static final String DUPLICATE_GOOGLE_MESSAGE = "이미 가입에 사용한 Google 계정입니다. Google로 로그인해 주세요.";
    private static final String UNVERIFIED_GOOGLE_EMAIL_MESSAGE =
            "이메일 확인이 끝나지 않은 Google 계정입니다. 이메일과 비밀번호로 가입해 주세요.";

    private final SignupTokenProvider signupTokenProvider;
    private final GoogleProofTokenProvider googleProofTokenProvider;
    private final TermCatalog termCatalog;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final AuthVerificationRepository verificationRepository;
    private final AccountTermConsentRepository consentRepository;
    private final CompanyInvitationRepository invitationRepository;
    private final CompanyCodeService companyCodeService;
    private final PasswordEncoder passwordEncoder;

    /**
     * 계정 생성, 약관 동의 기록, 인증·초대 사용 처리를 한 번에 저장한다. 하나라도 실패하면 모두 되돌린다.
     * 어떤 가입인지는 화면이 보낸 값이 아니라 가입 증표에 든 값으로 정한다.
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 비밀번호 확인 불일치, 필수 약관 미동의, 없는 약관, 명부 정보 누락,
     *                           401 AUTH_REQUIRED: 가입 증표가 만료·위조·이미 사용됨, 인증 뒤 명부 번호가 바뀜, 초대가 취소됨,
     *                           409 DUPLICATE_RESOURCE: 이미 가입한 임직원, 이미 쓰는 이메일,
     *                           409 INVALID_STATE: 약관이 바뀜, 퇴사했거나 명부 정보가 비어 있음
     */
    @Transactional
    public RegistrationResponse register(RegistrationRequest request) {
        if (!request.password().equals(request.passwordConfirmation())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PASSWORD_MISMATCH_MESSAGE);
        }
        return register(request.signupToken(), new Applicant(
                normalizeEmail(request.email()), request.password(), null, request.consents()), request.profile());
    }

    /**
     * Google 계정으로 가입시킨다. 비밀번호는 만들지 않고, Google이 확인해 준 이메일을 로그인 이메일로 쓴다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: Google 증표가 만료·위조되었거나 다른 가입 증표의 것
     *                           409 DUPLICATE_RESOURCE: 이미 다른 계정에 연결된 Google
     *                           409 INVALID_STATE: Google이 이메일 주인을 확인하지 않은 계정
     *                           그 밖의 오류는 register와 같다
     */
    @Transactional
    public RegistrationResponse registerWithGoogle(GoogleRegistrationRequest request) {
        GoogleIdentity google = googleProofTokenProvider.parse(request.googleProofToken(), request.signupToken());
        if (!google.emailVerified() || google.email() == null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, UNVERIFIED_GOOGLE_EMAIL_MESSAGE);
        }
        return register(request.signupToken(), new Applicant(
                normalizeEmail(google.email()), null, google.subject(), request.consents()), request.profile());
    }

    private RegistrationResponse register(String signupToken, Applicant applicant,
            RegistrationRequest.SignupProfile profile) {
        checkConsents(applicant.consents());
        return complete(signupToken, profile, (employee, role, now) -> createAccount(applicant, employee, role, now));
    }

    /**
     * 가입 증표를 확인하고, 증표가 가리키는 명부에 계정을 붙인 뒤 인증·초대를 사용 처리한다.
     * 새 계정 가입과 기존 계정 재소속(API-AUTH-016)이 함께 쓴다. 부르는 쪽의 트랜잭션 안에서 쓴다.
     *
     * @param connector 명부에 붙일 계정을 준비하는 방법. 명부 확인이 모두 끝난 뒤에 불린다
     * @throws BusinessException register에 적은 오류 중 비밀번호·약관·이메일을 뺀 것
     */
    RegistrationResponse complete(String signupToken, RegistrationRequest.SignupProfile profile,
            AccountConnector connector) {
        SignupTokenProvider.VerifiedToken token = signupTokenProvider.parse(signupToken);
        // 명부 행을 잠가 같은 사람의 가입 요청을 한 번에 하나씩 처리한다. 다른 조회보다 먼저 해야 최신 값을 읽는다.
        // 운영자의 초대 재발송도 같은 행을 잠그므로, 가입 도중에 링크가 취소되지 않는다.
        Employee employee = employeeRepository.findByIdForUpdate(token.employeeId())
                .orElseThrow(this::invalidToken);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);

        if (token.invitationId() != null) {
            return completeFirstCompanyAdmin(connector, profile, employee, token.invitationId(), now);
        }
        return completeEmployee(connector, profile, employee, token.verificationId(), now);
    }

    /** 문자 인증을 마친 임직원의 계정을 붙인다. 명부는 인사 담당자가 이미 다 채워 둔 상태여야 한다. */
    private RegistrationResponse completeEmployee(AccountConnector connector,
            RegistrationRequest.SignupProfile profile, Employee employee, Long verificationId, LocalDateTime now) {
        AuthVerification verification = verificationRepository.findById(verificationId)
                .filter(found -> found.isUsableForSignup(employee))
                .orElseThrow(this::invalidToken);
        if (profile != null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PROFILE_NOT_ALLOWED_MESSAGE);
        }
        if (!employee.isActive() || !employee.isProfileComplete()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, NOT_ALLOWED_MESSAGE);
        }
        checkNotRegistered(employee);

        Account account = connector.connect(employee, AccountRole.EMPLOYEE, now);
        verification.markUsed(now);

        return new RegistrationResponse(account.getId(), account.getRole(), RegistrationType.EMPLOYEE, true);
    }

    /** 초대 링크를 확인한 최초 인사 담당자의 계정을 붙이고, 비어 있던 명부를 채운 뒤 기업코드를 발급한다. */
    private RegistrationResponse completeFirstCompanyAdmin(AccountConnector connector,
            RegistrationRequest.SignupProfile profile, Employee employee, Long invitationId, LocalDateTime now) {
        // 링크를 열어 둔 사이에 만료·취소됐거나 이미 썼을 수 있어서 가입할 때 다시 확인한다.
        CompanyInvitation invitation = invitationRepository.findById(invitationId)
                .filter(found -> found.getEmployee().getId().equals(employee.getId()))
                .filter(found -> found.getUsedAt() == null && found.getRevokedAt() == null)
                .filter(found -> !found.isExpiredAt(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_INVITATION_MESSAGE));
        if (!employee.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_STATE, NOT_ALLOWED_MESSAGE);
        }
        checkNotRegistered(employee);
        fillProfile(employee, profile);

        Account account = connector.connect(employee, AccountRole.COMPANY_ADMIN, now);
        invitation.markUsed(now);
        // 계정 생성과 초대 사용 기록이 끝난 뒤에 불러야 한다. 여기서 실패하면 위에서 저장한 것도 모두 되돌린다.
        companyCodeService.issueCompanyCode(employee.getCompany().getId(), account.getId(), now);

        return new RegistrationResponse(
                account.getId(), account.getRole(), RegistrationType.FIRST_COMPANY_ADMIN, true);
    }

    private Account createAccount(Applicant applicant, Employee employee, AccountRole role, LocalDateTime now) {
        Account account = role == AccountRole.COMPANY_ADMIN
                ? Account.createCompanyAdmin(employee, applicant.email(), encodePassword(applicant))
                : Account.createEmployee(employee, applicant.email(), encodePassword(applicant));
        Account saved = saveAccount(account, applicant, now);
        saveConsents(saved, applicant.consents(), now);
        return saved;
    }

    private void checkNotRegistered(Employee employee) {
        if (accountRepository.existsByEmployeeId(employee.getId())) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, ALREADY_REGISTERED_MESSAGE);
        }
    }

    /** 명부의 빈칸을 채운다. 채운 뒤에도 빈칸이 남으면 가입시키지 않는다. */
    private void fillProfile(Employee employee, RegistrationRequest.SignupProfile profile) {
        if (profile != null) {
            employee.fillMissingProfile(
                    // 문자 인증에서 쓰는 형식에 맞춰 숫자만 저장한다.
                    profile.phoneNumber() == null ? null : profile.phoneNumber().replace("-", ""),
                    profile.birthDate(),
                    profile.gender(),
                    trim(profile.department()),
                    trim(profile.jobTitle()),
                    trim(profile.workEmail()),
                    profile.joinedOn());
        }
        if (!employee.isProfileComplete()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PROFILE_REQUIRED_MESSAGE);
        }
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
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

    private void saveConsents(Account account, List<RegistrationRequest.TermConsent> consents, LocalDateTime now) {
        consentRepository.saveAll(consents.stream()
                .map(consent -> AccountTermConsent.create(
                        account.getId(), consent.termCode(), consent.termVersion(), now))
                .toList());
    }

    /** 로그인할 때와 같은 방식으로 맞춰야 가입한 이메일로 로그인할 수 있다. */
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Google로 가입하면 비밀번호가 없으므로 해시도 없다. */
    private String encodePassword(Applicant applicant) {
        return applicant.password() == null ? null : passwordEncoder.encode(applicant.password());
    }

    private Account saveAccount(Account account, Applicant applicant, LocalDateTime now) {
        if (applicant.googleSubject() != null) {
            if (accountRepository.findByGoogleSubject(applicant.googleSubject()).isPresent()) {
                throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, DUPLICATE_GOOGLE_MESSAGE);
            }
            account.linkGoogle(applicant.googleSubject());
            account.markEmailVerified(now);   // Google이 이메일 주인을 확인해 준 경우만 여기까지 온다
        }
        if (accountRepository.findByEmail(account.getEmail()).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, DUPLICATE_EMAIL_MESSAGE);
        }
        try {
            return accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            // 위 확인과 저장 사이에 다른 사람이 같은 이메일로 먼저 가입하면 DB의 UNIQUE가 막는다.
            // 같은 Google 계정으로 먼저 가입한 경우도 이메일이 같으므로 같은 문구를 쓴다.
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, DUPLICATE_EMAIL_MESSAGE);
        }
    }

    private BusinessException invalidToken() {
        return new BusinessException(ErrorCode.AUTH_REQUIRED, SignupTokenProvider.INVALID_TOKEN_MESSAGE);
    }

    /** 확인이 끝난 명부 한 행에 붙일 계정을 준비한다(새로 만들거나, 쓰던 계정을 연결). */
    @FunctionalInterface
    interface AccountConnector {
        Account connect(Employee employee, AccountRole role, LocalDateTime now);
    }

    /** 가입하려는 사람이 낸 값. 비밀번호 가입이면 googleSubject가, Google 가입이면 password가 null이다. */
    private record Applicant(String email, String password, String googleSubject,
            List<RegistrationRequest.TermConsent> consents) {
    }
}
