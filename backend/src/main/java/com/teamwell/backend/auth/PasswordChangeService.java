package com.teamwell.backend.auth;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.account.AuthVerificationRepository;
import com.teamwell.backend.account.VerificationPurpose;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인한 본인의 비밀번호 변경(API-AUTH-020). 현재 비밀번호를 아는 사람만 바꿀 수 있다.
 */
@Service
@RequiredArgsConstructor
public class PasswordChangeService {

    private static final String PASSWORD_MISMATCH_MESSAGE = "비밀번호가 서로 다릅니다.";
    private static final String SAME_PASSWORD_MESSAGE = "현재 비밀번호와 다른 비밀번호를 입력해 주세요.";
    private static final String WRONG_PASSWORD_MESSAGE = "현재 비밀번호를 확인해 주세요.";
    private static final String NO_PASSWORD_MESSAGE = "Google로 로그인하는 계정이라 변경할 비밀번호가 없습니다.";
    private static final String LOCKED_MESSAGE = "비밀번호를 여러 번 틀렸습니다. 잠시 후 다시 시도해 주세요.";

    private final AuthService authService;
    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;
    private final AuthVerificationRepository verificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * 현재 비밀번호가 맞으면 새 비밀번호로 바꾸고, 지금 세션을 뺀 다른 로그인을 모두 끊는다.
     * 현재 비밀번호를 틀린 횟수는 로그인 실패와 함께 센다. 로그인된 화면에서 비밀번호를 계속 추측하지 못하게 한다.
     *
     * @param principal Access Token을 검사한 결과. 요청 값이 아니라 이 계정의 비밀번호만 바꾼다
     * @throws BusinessException 400 VALIDATION_FAILED: 새 비밀번호 확인 불일치, 현재와 같은 비밀번호
     *                           401 AUTH_REQUIRED: 폐기·만료된 세션
     *                           401 INVALID_CREDENTIALS: 현재 비밀번호가 틀림
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     *                           409 INVALID_STATE: 비밀번호가 없는 Google 전용 계정
     *                           429 RATE_LIMITED: 비밀번호를 여러 번 틀려서 잠김
     */
    @Transactional
    public void changePassword(AuthenticatedAccount principal, PasswordChangeRequest request) {
        if (!request.newPassword().equals(request.passwordConfirmation())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PASSWORD_MISMATCH_MESSAGE);
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, SAME_PASSWORD_MESSAGE);
        }
        // 계정 행을 먼저 잠근다. 동시에 두 번 요청하면 뒤 요청은 이미 바뀐 비밀번호와 비교하게 되어 실패한다.
        accountRepository.findByIdForUpdate(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Account account = authService.requireCurrentAccount(principal);
        if (account.getPasswordHash() == null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, NO_PASSWORD_MESSAGE);
        }

        loginAttemptLimiter.start(account.getEmail(), LOCKED_MESSAGE);
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, WRONG_PASSWORD_MESSAGE);
        }
        loginAttemptLimiter.succeed(account.getEmail());

        account.changePassword(passwordEncoder.encode(request.newPassword()));
        revokeOtherSessions(principal);
        // 바꾸기 전에 받아 둔 재설정 인증번호로 비밀번호를 다시 바꾸지 못하게 한다. 인증 시각은 UTC로 적는다.
        verificationRepository.revokeUnused(
                account.getId(), VerificationPurpose.PASSWORD_RESET_EMAIL, LocalDateTime.now(ZoneOffset.UTC));
    }

    private void revokeOtherSessions(AuthenticatedAccount principal) {
        // 세션 시각은 로그인·로그아웃과 같은 기준(서버 시각)으로 적는다.
        LocalDateTime now = LocalDateTime.now();
        if (principal.sessionId() == null) {
            // 개발용 토큰(local 전용)은 세션이 없어 남길 세션도 없다.
            authSessionRepository.revokeAllByAccountId(principal.accountId(), now);
            return;
        }
        authSessionRepository.revokeOthersByAccountId(principal.accountId(), principal.sessionId(), now);
    }
}
