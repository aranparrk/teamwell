package com.teamwell.backend.auth;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AuthVerification;
import com.teamwell.backend.account.AuthVerificationRepository;
import com.teamwell.backend.account.VerificationPurpose;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.employee.EmployeeRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.global.message.MessageSendException;
import com.teamwell.backend.global.message.SmsSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임직원 가입 문자 인증(API-AUTH-010·011). 명부에 등록된 휴대전화로 인증번호를 보내고, 입력한 번호가 맞는지 확인한다.
 */
@Service
public class SmsVerificationService {

    private static final String SEND_FAILED_MESSAGE = "인증번호를 발송하지 못했습니다.";
    private static final String WRONG_CODE_MESSAGE = "인증번호가 일치하지 않습니다.";
    private static final String EXPIRED_MESSAGE = "인증 시간이 만료되었습니다. 인증번호를 다시 받아 주세요.";
    private static final String TOO_MANY_FAILURES_MESSAGE = "인증번호를 여러 번 틀렸습니다. 잠시 후 다시 시도해 주세요.";

    private final AffiliationTokenProvider affiliationTokenProvider;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final AuthVerificationRepository verificationRepository;
    private final SmsCodeProvider smsCodeProvider;
    // 인증 증표도 Refresh Token처럼 "긴 랜덤 글자를 주고 해시만 저장"하는 방식이라 같은 도구를 쓴다.
    private final RefreshTokenProvider randomTokenProvider;
    private final SignupTokenProvider signupTokenProvider;
    private final SmsSendLimiter sendLimiter;
    private final SmsSender smsSender;
    private final Duration codeExpiration;
    private final Duration resendInterval;
    private final int maxFailures;

    public SmsVerificationService(
            AffiliationTokenProvider affiliationTokenProvider,
            EmployeeRepository employeeRepository,
            AccountRepository accountRepository,
            AuthVerificationRepository verificationRepository,
            SmsCodeProvider smsCodeProvider,
            RefreshTokenProvider randomTokenProvider,
            SignupTokenProvider signupTokenProvider,
            SmsSendLimiter sendLimiter,
            SmsSender smsSender,
            @Value("${teamwell.auth.sms-code-expiration}") Duration codeExpiration,
            @Value("${teamwell.auth.sms-resend-interval}") Duration resendInterval,
            @Value("${teamwell.auth.sms-max-failures}") int maxFailures
    ) {
        this.affiliationTokenProvider = affiliationTokenProvider;
        this.employeeRepository = employeeRepository;
        this.accountRepository = accountRepository;
        this.verificationRepository = verificationRepository;
        this.smsCodeProvider = smsCodeProvider;
        this.randomTokenProvider = randomTokenProvider;
        this.signupTokenProvider = signupTokenProvider;
        this.sendLimiter = sendLimiter;
        this.smsSender = smsSender;
        this.codeExpiration = codeExpiration;
        this.resendInterval = resendInterval;
        this.maxFailures = maxFailures;
    }

    /**
     * 인증번호를 새로 보내거나, 진행 중인 인증이 있으면 번호만 바꿔 다시 보낸다.
     * 문자를 보내지 못하면 예외로 저장까지 되돌려서, 먼저 받은 번호가 있으면 그대로 쓸 수 있고 바로 다시 요청할 수 있다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 증표 만료·위조, 그 사이 퇴사·번호 변경·가입,
     *                           429 RATE_LIMITED: 재발송 대기 시간 전, 인증번호를 너무 많이 틀림, 발송 횟수 초과,
     *                           503 SERVICE_UNAVAILABLE: 문자를 보내지 못함
     */
    @Transactional
    public SmsVerificationResponse send(String affiliationToken) {
        LocalDateTime now = currentTime();
        Employee employee = findTarget(affiliationToken);
        String phoneNumber = employee.getPhoneNumber();

        AuthVerification pending = findPending(employee, now);
        if (pending != null) {
            checkResendable(pending, now);
        }

        String code = smsCodeProvider.createCode();
        String verificationToken = randomTokenProvider.createToken();
        byte[] tokenHash = randomTokenProvider.hash(verificationToken);
        byte[] otpHmac = smsCodeProvider.hash(phoneNumber, code);

        AuthVerification verification;
        if (pending == null) {
            verification = verificationRepository.save(
                    AuthVerification.createSignupSms(employee, tokenHash, otpHmac, now.plus(codeExpiration)));
        } else {
            pending.reissue(tokenHash, otpHmac);
            verification = pending;
        }

        sendCode(phoneNumber, code);
        verification.markSent(now);

        return new SmsVerificationResponse(
                verificationToken,
                verification.getExpiresAt().toInstant(ZoneOffset.UTC),
                now.plus(resendInterval).toInstant(ZoneOffset.UTC),
                maxFailures - verification.getFailedAttempts());
    }

    /**
     * 입력한 인증번호가 맞으면 인증을 끝내고 가입 증표를 준다.
     * 틀리면 예외를 던지지만 틀린 횟수는 저장돼야 하므로, 이 예외로는 저장을 되돌리지 않는다(noRollbackFor).
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 인증번호가 틀림,
     *                           401 AUTH_REQUIRED: 소속 확인 증표가 무효, 인증 만료, 재발송 전의 증표, 이미 끝난 인증,
     *                           429 RATE_LIMITED: 허용 횟수만큼 틀림(만료될 때까지 맞는 번호도 막음)
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public SmsVerificationConfirmResponse confirm(SmsVerificationConfirmRequest request) {
        LocalDateTime now = currentTime();
        Employee employee = findTarget(request.affiliationToken());

        AuthVerification pending = findPending(employee, now);
        byte[] tokenHash = randomTokenProvider.hash(request.verificationToken());
        if (pending == null || !MessageDigest.isEqual(pending.getTokenHash(), tokenHash)) {
            // TODO(#57): 팀이 VERIFICATION_EXPIRED 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.AUTH_REQUIRED, EXPIRED_MESSAGE);
        }
        checkFailures(pending);

        byte[] otpHmac = smsCodeProvider.hash(employee.getPhoneNumber(), request.code());
        if (!MessageDigest.isEqual(pending.getOtpHmac(), otpHmac)) {
            pending.recordFailure();
            checkFailures(pending);
            // TODO(#57): 팀이 INVALID_VERIFICATION_CODE 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, WRONG_CODE_MESSAGE);
        }

        pending.markVerified(now);
        SignupTokenProvider.IssuedToken issued = signupTokenProvider.createToken(pending);
        return new SmsVerificationConfirmResponse(issued.token(), RegistrationType.EMPLOYEE, issued.expiresAt());
    }

    /** DB 시각 칸이 초 단위라 맞춘다. 맞추지 않으면 저장할 때 반올림돼 응답과 달라진다. */
    private LocalDateTime currentTime() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    /** 증표가 가리키는 임직원을 찾는다. 소속 확인 뒤에 명부가 바뀌었을 수 있어 가입 조건을 다시 확인한다. */
    private Employee findTarget(String affiliationToken) {
        AffiliationTokenProvider.VerifiedToken token = affiliationTokenProvider.parse(affiliationToken);
        return employeeRepository.findByIdForUpdate(token.employeeId())
                .filter(Employee::isActive)
                .filter(Employee::isProfileComplete)
                .filter(employee -> token.matchesPhone(employee.getPhoneNumber()))
                .filter(employee -> !accountRepository.existsByEmployeeId(employee.getId()))
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.AUTH_REQUIRED, AffiliationTokenProvider.INVALID_TOKEN_MESSAGE));
    }

    /**
     * 아직 끝나지 않은 인증을 찾는다. 없으면 null이다.
     * 증표가 아니라 임직원으로 찾으므로, 다른 브라우저에서 다시 시작해도 틀린 횟수가 이어진다.
     */
    private AuthVerification findPending(Employee employee, LocalDateTime now) {
        return verificationRepository
                .findFirstByEmployeeIdAndPurposeOrderByIdDesc(employee.getId(), VerificationPurpose.SIGNUP_SMS)
                .filter(verification -> verification.isPending(now))
                .orElse(null);
    }

    private void checkFailures(AuthVerification pending) {
        if (pending.getFailedAttempts() >= maxFailures) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, TOO_MANY_FAILURES_MESSAGE);
        }
    }

    private void checkResendable(AuthVerification pending, LocalDateTime now) {
        checkFailures(pending);
        LocalDateTime lastSentAt = pending.getLastSentAt();
        if (lastSentAt != null && now.isBefore(lastSentAt.plus(resendInterval))) {
            throw new BusinessException(ErrorCode.RATE_LIMITED);
        }
    }

    private void sendCode(String phoneNumber, String code) {
        sendLimiter.start(phoneNumber);
        try {
            smsSender.send(phoneNumber, "[TEAM·WELL] 인증번호 [" + code + "]를 입력해 주세요.");
        } catch (MessageSendException e) {
            sendLimiter.fail(phoneNumber);
            // TODO(#57): 팀이 SMS_DELIVERY_FAILED 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, SEND_FAILED_MESSAGE);
        }
    }
}
