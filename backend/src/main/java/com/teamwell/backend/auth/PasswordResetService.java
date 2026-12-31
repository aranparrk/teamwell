package com.teamwell.backend.auth;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.account.AuthVerification;
import com.teamwell.backend.account.AuthVerificationRepository;
import com.teamwell.backend.account.VerificationPurpose;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import com.teamwell.backend.global.message.MessageSendException;
import com.teamwell.backend.global.message.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 비밀번호 재설정(API-AUTH-017~019). 이메일로 계정을 찾아 명부 휴대전화로 인증번호를 보내고, 맞으면 비밀번호를 바꾼다.
 * <p>
 * 계정이 있는지는 어떤 응답으로도 드러내지 않는다. 대상이 아니면 저장하지 않은 가짜 증표를 같은 모양으로 준다.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final String REQUESTED_MESSAGE = "가입된 계정이라면 등록된 휴대전화로 인증번호를 보냈어요.";
    private static final String RESENT_MESSAGE = "가입된 계정이라면 등록된 휴대전화로 인증번호를 다시 보냈어요.";
    private static final String PASSWORD_MISMATCH_MESSAGE = "비밀번호가 서로 다릅니다.";
    private static final String WRONG_CODE_MESSAGE = "인증번호가 맞지 않거나 만료되었습니다.";
    private static final String TOO_MANY_FAILURES_MESSAGE = "인증번호를 여러 번 틀렸습니다. 처음부터 다시 진행해 주세요.";

    private final AccountRepository accountRepository;
    private final AuthVerificationRepository verificationRepository;
    private final AuthSessionRepository authSessionRepository;
    private final SmsCodeProvider smsCodeProvider;
    // 재설정 증표도 Refresh Token처럼 "긴 랜덤 글자를 주고 해시만 저장"하는 방식이라 같은 도구를 쓴다.
    private final RefreshTokenProvider randomTokenProvider;
    private final PasswordResetLimiter resetLimiter;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final PasswordEncoder passwordEncoder;
    private final SmsSendLimiter sendLimiter;
    private final SmsSender smsSender;
    private final TransactionTemplate transactionTemplate;
    private final TaskExecutor taskExecutor;
    private final Duration codeExpiration;
    private final Duration resendInterval;
    private final int maxFailures;

    public PasswordResetService(
            AccountRepository accountRepository,
            AuthVerificationRepository verificationRepository,
            AuthSessionRepository authSessionRepository,
            SmsCodeProvider smsCodeProvider,
            RefreshTokenProvider randomTokenProvider,
            PasswordResetLimiter resetLimiter,
            LoginAttemptLimiter loginAttemptLimiter,
            PasswordEncoder passwordEncoder,
            SmsSendLimiter sendLimiter,
            SmsSender smsSender,
            TransactionTemplate transactionTemplate,
            @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
            @Value("${teamwell.auth.sms-code-expiration}") Duration codeExpiration,
            @Value("${teamwell.auth.sms-resend-interval}") Duration resendInterval,
            @Value("${teamwell.auth.sms-max-failures}") int maxFailures
    ) {
        this.accountRepository = accountRepository;
        this.verificationRepository = verificationRepository;
        this.authSessionRepository = authSessionRepository;
        this.smsCodeProvider = smsCodeProvider;
        this.randomTokenProvider = randomTokenProvider;
        this.resetLimiter = resetLimiter;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.passwordEncoder = passwordEncoder;
        this.sendLimiter = sendLimiter;
        this.smsSender = smsSender;
        this.transactionTemplate = transactionTemplate;
        this.taskExecutor = taskExecutor;
        this.codeExpiration = codeExpiration;
        this.resendInterval = resendInterval;
        this.maxFailures = maxFailures;
    }

    /**
     * 재설정을 시작한다. 대상 계정이면 인증 한 건을 저장하고 문자를 보낸다. 대상이 아니어도 같은 응답을 준다.
     * 문자는 응답과 따로 보낸다. 같이 보내면 대상일 때만 응답이 느려져 가입 여부가 드러난다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 같은 이메일이나 같은 IP의 요청이 너무 많음(없는 이메일도 같음)
     */
    public PasswordResetResponse request(PasswordResetRequest request, String clientIp) {
        // DB에는 앞뒤 공백 없이 소문자로 저장되어 있으므로 같은 방식으로 맞춰서 찾는다.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        resetLimiter.startRequest(email, clientIp);

        LocalDateTime now = currentTime();
        String resetToken = randomTokenProvider.createToken();
        byte[] tokenHash = randomTokenProvider.hash(resetToken);
        resetLimiter.recordFirstSend(tokenHash);
        // 문자를 보내기 전에 저장을 끝내야, 먼저 도착한 인증번호를 입력해도 찾을 수 있다.
        Optional<IssuedCode> issued = transactionTemplate.execute(status -> issue(email, tokenHash, now));
        issued.ifPresent(code -> taskExecutor.execute(() -> sendCode(code)));

        return new PasswordResetResponse(
                resetToken,
                now.plus(codeExpiration).toInstant(ZoneOffset.UTC),
                now.plus(resendInterval).toInstant(ZoneOffset.UTC),
                REQUESTED_MESSAGE);
    }

    /**
     * 같은 증표로 인증번호만 새로 보낸다. 입력 마감 시각과 틀린 횟수는 그대로 이어진다.
     * 증표가 가짜거나 만료·사용·폐기됐으면 보내지 않지만 같은 응답을 준다.
     *
     * @throws BusinessException 429 RATE_LIMITED: 재발송 대기 시간 전, 재발송 횟수 초과(가짜 증표도 같음)
     */
    public PasswordResetResendResponse resend(String resetToken, String clientIp) {
        byte[] tokenHash = randomTokenProvider.hash(resetToken);
        resetLimiter.startResend(tokenHash, clientIp);

        LocalDateTime now = currentTime();
        Optional<IssuedCode> issued = transactionTemplate.execute(status -> reissue(tokenHash, now));
        issued.ifPresent(code -> taskExecutor.execute(() -> sendCode(code)));

        return new PasswordResetResendResponse(now.plus(resendInterval).toInstant(ZoneOffset.UTC), RESENT_MESSAGE);
    }

    /**
     * 인증번호가 맞으면 비밀번호를 바꾸고 그 계정의 모든 로그인을 끊는다. 새로 로그인시키지는 않는다.
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 비밀번호 확인 불일치, 인증번호가 틀림,
     *                           증표가 가짜거나 만료·사용·폐기됨(가입 여부가 드러나지 않게 구분하지 않음),
     *                           429 RATE_LIMITED: 인증번호를 허용 횟수만큼 틀림(가짜 증표도 같음)
     */
    public void complete(PasswordResetCompleteRequest request, String clientIp) {
        if (!request.newPassword().equals(request.passwordConfirmation())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PASSWORD_MISMATCH_MESSAGE);
        }
        byte[] tokenHash = randomTokenProvider.hash(request.resetToken());
        boolean lastAttempt = resetLimiter.startCodeCheck(tokenHash, clientIp);

        LocalDateTime now = currentTime();
        // 틀린 횟수는 저장돼야 하므로, 저장을 끝낸 다음 밖에서 예외를 던진다.
        Optional<String> changedEmail = transactionTemplate.execute(status -> changePassword(tokenHash, request, now));
        if (changedEmail.isEmpty()) {
            if (lastAttempt) {
                throw new BusinessException(ErrorCode.RATE_LIMITED, TOO_MANY_FAILURES_MESSAGE);
            }
            // TODO(#59): 팀이 INVALID_VERIFICATION_CODE 코드를 합의하면 바꾼다.
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, WRONG_CODE_MESSAGE);
        }
        // 비밀번호를 여러 번 틀려 잠긴 뒤 재설정한 사람이 새 비밀번호로 바로 로그인할 수 있게 잠금을 푼다.
        loginAttemptLimiter.succeed(changedEmail.get());
    }

    /** 대상 계정이면 이전 재설정을 폐기하고 새 인증을 저장한다. 대상이 아니면 아무것도 저장하지 않고 빈 값을 준다. */
    private Optional<IssuedCode> issue(String email, byte[] tokenHash, LocalDateTime now) {
        // 계정 행을 잠가 같은 계정의 요청을 한 번에 하나씩 처리한다. 그래야 유효한 재설정이 한 건만 남는다.
        return accountRepository.findByEmailForUpdate(email)
                .filter(Account::canResetPassword)
                .map(account -> {
                    String phoneNumber = account.getEmployee().getPhoneNumber();
                    String code = smsCodeProvider.createCode();
                    verificationRepository.revokeUnused(
                            account.getId(), VerificationPurpose.PASSWORD_RESET_EMAIL, now);
                    AuthVerification verification = verificationRepository.save(AuthVerification.createPasswordReset(
                            account,
                            tokenHash,
                            smsCodeProvider.hash(phoneNumber, code),
                            now.plus(codeExpiration)));
                    return new IssuedCode(verification.getId(), phoneNumber, code);
                });
    }

    private Optional<IssuedCode> reissue(byte[] tokenHash, LocalDateTime now) {
        return findPending(tokenHash, now).map(verification -> {
            String phoneNumber = verification.getAccount().getEmployee().getPhoneNumber();
            String code = smsCodeProvider.createCode();
            verification.reissuePasswordResetCode(smsCodeProvider.hash(phoneNumber, code));
            return new IssuedCode(verification.getId(), phoneNumber, code);
        });
    }

    /** 인증번호가 맞으면 비밀번호를 바꾸고 계정 이메일을 준다. 틀리면 횟수만 늘리고 빈 값을 준다. */
    private Optional<String> changePassword(byte[] tokenHash, PasswordResetCompleteRequest request,
            LocalDateTime now) {
        AuthVerification verification = findPending(tokenHash, now).orElse(null);
        if (verification == null) {
            return Optional.empty();
        }
        Account account = verification.getAccount();
        // 지금 명부 번호로 비교한다. 문자를 받은 뒤 번호가 바뀌었으면 맞지 않아 다시 받아야 한다.
        byte[] otpHmac = smsCodeProvider.hash(account.getEmployee().getPhoneNumber(), request.smsCode());
        if (!MessageDigest.isEqual(verification.getOtpHmac(), otpHmac)) {
            verification.recordFailure();
            if (verification.getFailedAttempts() >= maxFailures) {
                verification.revoke(now);
            }
            return Optional.empty();
        }

        verification.markVerified(now);
        verification.markUsed(now);
        account.changePassword(passwordEncoder.encode(request.newPassword()));
        // 세션 시각은 로그인·로그아웃과 같은 기준(서버 시각)으로 적는다.
        authSessionRepository.revokeAllByAccountId(account.getId(), LocalDateTime.now());
        return Optional.of(account.getEmail());
    }

    /** 아직 쓸 수 있는 재설정 인증을 계정과 함께 잠그고 찾는다. 요청한 뒤 퇴사 등으로 대상이 아니게 됐으면 빈 값이다. */
    private Optional<AuthVerification> findPending(byte[] tokenHash, LocalDateTime now) {
        return accountRepository.findByVerificationTokenHashForUpdate(tokenHash)
                .filter(Account::canResetPassword)
                .flatMap(account -> verificationRepository.findByTokenHashForUpdate(tokenHash))
                .filter(verification -> verification.getPurpose() == VerificationPurpose.PASSWORD_RESET_EMAIL)
                .filter(verification -> verification.isPending(now));
    }

    /** 응답이 나간 뒤 다른 스레드에서 돈다. 실패해도 사용자에게 알리지 않고(가입 여부 비노출) 로그만 남긴다. */
    private void sendCode(IssuedCode issued) {
        try {
            sendLimiter.start(issued.phoneNumber());
        } catch (BusinessException e) {
            log.warn("비밀번호 재설정 문자를 보내지 않았습니다. 같은 번호의 발송 횟수 초과. verificationId={}",
                    issued.verificationId());
            return;
        }
        try {
            smsSender.send(issued.phoneNumber(), "[TEAM·WELL] 비밀번호 재설정 인증번호 [" + issued.code() + "]를 입력해 주세요.");
        } catch (MessageSendException e) {
            sendLimiter.fail(issued.phoneNumber());
            log.warn("비밀번호 재설정 문자를 보내지 못했습니다. verificationId={}", issued.verificationId(), e);
            return;
        }
        LocalDateTime sentAt = currentTime();
        transactionTemplate.executeWithoutResult(
                status -> verificationRepository.updateLastSentAt(issued.verificationId(), sentAt));
    }

    /** DB 시각 칸이 초 단위라 맞춘다. 맞추지 않으면 저장할 때 반올림돼 응답과 달라진다. */
    private LocalDateTime currentTime() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    /** 저장을 마치고 문자로 보낼 값. 인증번호 원문이 있으므로 로그에 남기지 않는다. */
    private record IssuedCode(Long verificationId, String phoneNumber, String code) {
    }
}
