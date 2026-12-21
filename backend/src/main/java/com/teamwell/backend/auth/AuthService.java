package com.teamwell.backend.auth;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.account.AuthSession;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인 세션을 만든다(API-AUTH-001).
 * <p>
 * 계정 상태·역할·소속은 여기(로그인)와 토큰 갱신에서만 확인한다. 일반 요청은 JWT 서명·만료만 본다.
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    /** 소속 없음 전용 코드(AFFILIATION_REQUIRED)는 팀 합의 전이라 FORBIDDEN으로 대신한다. */
    private static final String AFFILIATION_REQUIRED_MESSAGE = "소속된 기업이 없어 로그인할 수 없습니다.";
    private static final String DISABLED_ACCOUNT_MESSAGE = "로그인할 수 없는 계정입니다. 담당자에게 문의해 주세요.";

    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenProvider refreshTokenProvider;

    /**
     * 없는 이메일·비밀번호 없는 계정일 때도 비교하는 가짜 해시.
     * 계정이 있을 때만 Argon2 비교를 하면 응답 시간 차이로 가입 여부가 드러나므로, 없을 때도 같은 비용을 쓴다.
     */
    private final String dummyPasswordHash;

    public AuthService(AccountRepository accountRepository, AuthSessionRepository authSessionRepository,
            PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider,
            RefreshTokenProvider refreshTokenProvider) {
        this.accountRepository = accountRepository;
        this.authSessionRepository = authSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenProvider = refreshTokenProvider;
        this.dummyPasswordHash = passwordEncoder.encode("teamwell-dummy-password-for-timing");
    }

    /**
     * 이메일·비밀번호를 확인하고 새 세션을 만든다.
     *
     * @return 응답 본문과, 쿠키로 내려줄 Refresh Token 원문·만료 시각
     * @throws BusinessException 401 INVALID_CREDENTIALS: 없는 이메일·틀린 비밀번호·비밀번호 없는 계정(구분하지 않음)
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     */
    @Transactional
    public LoginResult login(LoginRequest request) {
        // DB에는 앞뒤 공백 없이 소문자로 저장되어 있으므로 같은 방식으로 맞춰서 찾는다.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Optional<Account> found = accountRepository.findByEmail(email);

        String storedHash = found.map(Account::getPasswordHash).orElse(null);
        // 해시가 없어도(계정 없음·Google 전용) 가짜 해시와 비교해 처리 시간을 맞춘다. 결과는 무조건 실패로 본다.
        boolean matches = passwordEncoder.matches(request.password(),
                storedHash != null ? storedHash : dummyPasswordHash);
        if (storedHash == null || !matches) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        Account account = found.get();

        // 비밀번호가 맞은 다음에만 상태를 알려 준다. 틀린 비밀번호로는 계정 상태를 알아낼 수 없다.
        if (account.getDisabledAt() != null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, DISABLED_ACCOUNT_MESSAGE);
        }
        Employee employee = account.getEmployee();
        if (account.getRole() != AccountRole.OPERATOR && (employee == null || employee.getEndedAt() != null)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, AFFILIATION_REQUIRED_MESSAGE);
        }

        // Refresh Token은 원문을 쿠키로만 주고 DB에는 해시만 저장한다. 만료는 로그인 시점 기준 절대 시간이다.
        String refreshToken = refreshTokenProvider.createToken();
        LocalDateTime refreshExpiresAt = LocalDateTime.now().plus(refreshTokenProvider.getRefreshTokenExpiration());
        AuthSession session = authSessionRepository.save(
                AuthSession.create(account, refreshTokenProvider.hash(refreshToken), refreshExpiresAt));

        String accessToken = jwtTokenProvider.createAccessToken(account.getId(), session.getId(), account.getRole());
        // 만료 시각은 방금 만든 토큰에서 그대로 꺼내 응답과 토큰이 어긋나지 않게 한다.
        LoginResponse response = new LoginResponse(
                accessToken,
                TOKEN_TYPE,
                jwtTokenProvider.parse(accessToken).getExpiration().toInstant(),
                account.getId(),
                account.getRole(),
                employee != null ? employee.getCompany().getId() : null,
                employee != null ? employee.getId() : null);
        return new LoginResult(response, refreshToken, refreshExpiresAt);
    }

    /**
     * 로그인 결과. 컨트롤러가 response는 본문으로, refreshToken은 쿠키로 내려준다. API 응답 DTO가 아니다.
     *
     * @param refreshTokenExpiresAt 쿠키 Max-Age 계산용 절대 만료 시각
     */
    public record LoginResult(LoginResponse response, String refreshToken, LocalDateTime refreshTokenExpiresAt) {
    }
}
