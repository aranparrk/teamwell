package com.teamwell.backend.auth;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.global.error.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 로그인한 사람이 중요한 일(비밀번호 변경, Google 계정 연결)을 하기 전에 현재 비밀번호를 다시 확인한다.
 * 틀린 횟수는 로그인 실패와 함께 센다. 로그인된 화면에서 비밀번호를 계속 추측하지 못하게 한다.
 */
@Component
@RequiredArgsConstructor
public class CurrentPasswordVerifier {

    private static final String WRONG_PASSWORD_MESSAGE = "현재 비밀번호를 확인해 주세요.";
    private static final String LOCKED_MESSAGE = "비밀번호를 %d번 틀려 %d분 동안 다시 시도할 수 없습니다. "
            + "비밀번호를 잊었다면 비밀번호 재설정을 이용해 주세요.";

    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * @param account 비밀번호가 있는 계정
     * @throws BusinessException 401 INVALID_CREDENTIALS: 현재 비밀번호가 틀림
     *                           429 RATE_LIMITED: 비밀번호를 여러 번 틀려서 잠김
     */
    public void verify(Account account, String currentPassword) {
        int attempt = loginAttemptLimiter.start(account.getEmail(), LOCKED_MESSAGE);
        if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            throw loginAttemptLimiter.failure(attempt, WRONG_PASSWORD_MESSAGE, LOCKED_MESSAGE);
        }
        loginAttemptLimiter.succeed(account.getEmail());
    }
}
