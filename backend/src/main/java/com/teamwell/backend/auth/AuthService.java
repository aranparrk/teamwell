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
 * 로그인 세션을 만들고(API-AUTH-001), Refresh Token으로 Access Token을 다시 발급하고(API-AUTH-005), 세션을 폐기하고(API-AUTH-006), 내 정보를 준다(API-AUTH-007).
 * <p>
 * 계정 상태·역할·소속은 여기(로그인)와 토큰 갱신에서만 확인한다. 일반 요청은 JWT 서명·만료만 본다.
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    /** 소속 없음 전용 코드(AFFILIATION_REQUIRED)는 팀 합의 전이라 FORBIDDEN으로 대신한다. */
    private static final String AFFILIATION_REQUIRED_MESSAGE = "소속된 기업이 없어 로그인할 수 없습니다. "
            + "새 회사에 입사했다면 회원가입에서 쓰던 계정을 연결해 주세요.";
    static final String DISABLED_ACCOUNT_MESSAGE = "로그인할 수 없는 계정입니다. 담당자에게 문의해 주세요.";

    private static final String GOOGLE_NOT_LINKED_MESSAGE =
            "이 Google 계정에 연결된 계정이 없습니다. 이메일로 로그인한 뒤 마이페이지에서 연결해 주세요.";

    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenProvider refreshTokenProvider;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * 없는 이메일·비밀번호 없는 계정일 때도 비교하는 가짜 해시.
     * 계정이 있을 때만 Argon2 비교를 하면 응답 시간 차이로 가입 여부가 드러나므로, 없을 때도 같은 비용을 쓴다.
     */
    private final String dummyPasswordHash;

    public AuthService(AccountRepository accountRepository, AuthSessionRepository authSessionRepository,
            PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider,
            RefreshTokenProvider refreshTokenProvider, LoginAttemptLimiter loginAttemptLimiter) {
        this.accountRepository = accountRepository;
        this.authSessionRepository = authSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.refreshTokenProvider = refreshTokenProvider;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.dummyPasswordHash = passwordEncoder.encode("teamwell-dummy-password-for-timing");
    }

    /**
     * 이메일·비밀번호를 확인하고 새 세션을 만든다.
     *
     * @return 응답 본문과, 쿠키로 내려줄 Refresh Token 원문·만료 시각
     * @throws BusinessException 401 INVALID_CREDENTIALS: 없는 이메일·틀린 비밀번호·비밀번호 없는 계정(구분하지 않음)
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     *                           429 RATE_LIMITED: 여러 번 틀려서 잠긴 이메일(없는 이메일도 같음)
     */
    @Transactional
    public LoginResult login(LoginRequest request) {
        Account account = verifyPassword(request.email(), request.password());
        // 비밀번호가 맞은 다음에만 상태를 알려 준다. 틀린 비밀번호로는 계정 상태를 알아낼 수 없다.
        requireUsable(account);
        return startSession(account);
    }

    /**
     * 이메일·비밀번호가 맞는 계정을 찾는다. 계정 상태와 소속은 보지 않으므로 부르는 쪽에서 확인한다.
     * 재소속 본인 인증도 이 메서드를 써서, 틀린 횟수를 로그인과 함께 센다.
     *
     * @throws BusinessException 401 INVALID_CREDENTIALS: 없는 이메일·틀린 비밀번호·비밀번호 없는 계정(구분하지 않음)
     *                           429 RATE_LIMITED: 여러 번 틀려서 잠긴 이메일(없는 이메일도 같음)
     */
    Account verifyPassword(String rawEmail, String password) {
        // DB에는 앞뒤 공백 없이 소문자로 저장되어 있으므로 같은 방식으로 맞춰서 찾는다.
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        int attempt = loginAttemptLimiter.start(email);
        Optional<Account> found = accountRepository.findByEmail(email);

        String storedHash = found.map(Account::getPasswordHash).orElse(null);
        // 해시가 없어도(계정 없음·Google 전용) 가짜 해시와 비교해 처리 시간을 맞춘다. 결과는 무조건 실패로 본다.
        boolean matches = passwordEncoder.matches(password,
                storedHash != null ? storedHash : dummyPasswordHash);
        if (storedHash == null || !matches) {
            throw loginAttemptLimiter.failure(attempt, ErrorCode.INVALID_CREDENTIALS.getDefaultMessage(),
                    LoginAttemptLimiter.LOCKED_MESSAGE);
        }
        loginAttemptLimiter.succeed(email);
        return found.get();
    }

    /**
     * Google이 확인해 준 사용자(sub)에 연결된 계정으로 새 세션을 만든다(API-AUTH-004 LOGIN).
     * 연결된 계정이 없으면 만들지 않는다. 이메일이 같아도 자동으로 연결하지 않는다.
     *
     * @throws BusinessException 401 INVALID_CREDENTIALS: 이 Google 계정이 연결된 계정이 없음
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     */
    @Transactional
    public LoginResult loginWithGoogle(String googleSubject) {
        Account account = accountRepository.findByGoogleSubject(googleSubject)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS, GOOGLE_NOT_LINKED_MESSAGE));
        requireUsable(account);
        return startSession(account);
    }

    /** 로그인 공통: 새 세션을 저장하고 토큰을 발급한다. 계정 상태와 소속을 확인한 뒤, 부르는 쪽의 트랜잭션 안에서 쓴다. */
    LoginResult startSession(Account account) {
        // Refresh Token은 원문을 쿠키로만 주고 DB에는 해시만 저장한다. 만료는 로그인 시점 기준 절대 시간이다.
        String refreshToken = refreshTokenProvider.createToken();
        LocalDateTime refreshExpiresAt = LocalDateTime.now().plus(refreshTokenProvider.getRefreshTokenExpiration());
        AuthSession session = authSessionRepository.save(
                AuthSession.create(account, refreshTokenProvider.hash(refreshToken), refreshExpiresAt));

        return issue(account, session, refreshToken);
    }

    /**
     * Refresh Token(쿠키)으로 Access Token을 다시 발급하고 Refresh Token을 새 값으로 바꾼다(회전).
     * <p>
     * 같은 세션 행의 해시만 바꾸고 만료 시각은 그대로 둔다(로그인 후 8시간 고정). 이전 토큰은 더 이상 찾히지 않아 401이 된다.
     *
     * @param refreshToken 쿠키 TW_REFRESH 값. 쿠키가 없으면 null
     * @throws BusinessException 401 AUTH_REQUIRED: 쿠키 없음, 없는(이미 회전된) 토큰, 만료·폐기된 세션
     *                           403 FORBIDDEN: 로그인 후 계정이 비활성되었거나 소속이 끝남
     */
    @Transactional
    public LoginResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.AUTH_REQUIRED);
        }
        LocalDateTime now = LocalDateTime.now();
        AuthSession session = authSessionRepository
                .findByTokenHashForUpdate(refreshTokenProvider.hash(refreshToken))
                .filter(found -> found.isActive(now))
                // 없는 토큰·만료·폐기를 구분하지 않는다. 어느 경우든 다시 로그인해야 한다.
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));

        // 일반 요청은 DB를 다시 보지 않으므로, 계정 상태·소속 변화는 여기서 잡는다.
        Account account = session.getAccount();
        requireUsable(account);

        String newRefreshToken = refreshTokenProvider.createToken();
        session.rotate(refreshTokenProvider.hash(newRefreshToken));   // 트랜잭션이 끝나면 JPA가 UPDATE를 보낸다

        return issue(account, session, newRefreshToken);
    }

    /**
     * 요청한 세션을 폐기한다. 같은 요청을 여러 번 보내도 결과가 같다(멱등).
     * <p>
     * 쿠키가 있으면 쿠키의 세션을, 없으면 Access Token의 sid 세션을 폐기한다. 둘 다 없거나 이미 폐기된 세션이면 아무것도 하지 않는다.
     * 이미 발급된 Access Token은 만료(15분)까지 남는다. 일반 요청은 DB를 보지 않기로 했기 때문이다.
     *
     * @param refreshToken 쿠키 TW_REFRESH 값. 없으면 null
     * @param principal    Access Token을 검사한 결과. 토큰이 없거나 만료됐으면 null
     * @throws BusinessException 403 FORBIDDEN: 쿠키와 Access Token이 서로 다른 세션(남의 세션을 폐기하지 못하게)
     */
    @Transactional
    public void logout(String refreshToken, AuthenticatedAccount principal) {
        AuthSession fromCookie = null;
        if (refreshToken != null && !refreshToken.isBlank()) {
            fromCookie = authSessionRepository
                    .findByTokenHashForUpdate(refreshTokenProvider.hash(refreshToken))
                    .orElse(null);
        }
        if (fromCookie != null && principal != null && !fromCookie.getId().equals(principal.sessionId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "잘못된 요청입니다. 다시 로그인해 주세요.");
        }

        AuthSession target = fromCookie;
        // 개발용 토큰(local 전용)은 세션 없이 발급되어 sid가 없다. 폐기할 세션이 없으므로 건너뛴다.
        if (target == null && principal != null && principal.sessionId() != null) {
            // 토큰의 sid가 정말 그 계정의 세션인지 한 번 더 확인한다.
            target = authSessionRepository.findById(principal.sessionId())
                    .filter(session -> session.getAccount().getId().equals(principal.accountId()))
                    .orElse(null);
        }
        if (target != null) {
            target.revoke(LocalDateTime.now());   // 이미 폐기된 세션이면 처음 시각을 유지한다
        }
    }

    /**
     * 지금 로그인한 사람의 정보를 준다. 요청 값이 아니라 토큰의 계정·세션으로만 찾는다(본인 정보만).
     * <p>
     * 화면을 처음 열 때 한 번 부르는 조회라, 일반 요청과 달리 세션·계정 상태·소속을 DB에서 다시 확인한다.
     *
     * @param principal Access Token을 검사한 결과
     * @throws BusinessException 401 AUTH_REQUIRED: 세션이 폐기(로그아웃)·만료되었거나 다른 계정의 세션
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     */
    @Transactional(readOnly = true)
    public MeResponse me(AuthenticatedAccount principal) {
        return MeResponse.of(requireCurrentAccount(principal));
    }

    /**
     * 토큰의 계정·세션이 지금도 쓸 수 있는지 DB에서 확인하고 계정을 준다. 부르는 쪽의 트랜잭션 안에서 쓴다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 세션이 폐기(로그아웃)·만료되었거나 다른 계정의 세션
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     */
    Account requireCurrentAccount(AuthenticatedAccount principal) {
        if (principal.sessionId() == null) {
            // 개발용 토큰(local 전용, /api/v1/dev/tokens)은 세션 없이 발급되어 sid가 없다. 세션 확인 없이 계정만 본다.
            // 일반 로그인 토큰에는 항상 sid가 있고, 서명 키 없이는 sid 없는 토큰을 만들 수 없다.
            Account account = accountRepository.findById(principal.accountId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
            requireUsable(account);
            return account;
        }
        LocalDateTime now = LocalDateTime.now();
        AuthSession session = authSessionRepository.findById(principal.sessionId())
                .filter(found -> found.getAccount().getId().equals(principal.accountId()))
                .filter(found -> found.isActive(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Account account = session.getAccount();
        requireUsable(account);
        return account;
    }

    /** 로그인·갱신 공통: 비활성 계정이거나, 운영자가 아닌데 현재 소속이 없으면 막는다. */
    private void requireUsable(Account account) {
        if (account.getDisabledAt() != null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, DISABLED_ACCOUNT_MESSAGE);
        }
        Employee employee = account.getEmployee();
        if (account.getRole() != AccountRole.OPERATOR && (employee == null || employee.getEndedAt() != null)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, AFFILIATION_REQUIRED_MESSAGE);
        }
    }

    /** 로그인·갱신 공통: 세션 번호(sid)를 담은 Access Token을 만들고 응답을 꾸린다. */
    private LoginResult issue(Account account, AuthSession session, String refreshToken) {
        Employee employee = account.getEmployee();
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
        return new LoginResult(response, refreshToken, session.getExpiresAt());
    }

    /**
     * 로그인·갱신 결과. 컨트롤러가 response는 본문으로, refreshToken은 쿠키로 내려준다. API 응답 DTO가 아니다.
     *
     * @param refreshTokenExpiresAt 쿠키 Max-Age 계산용 절대 만료 시각
     */
    public record LoginResult(LoginResponse response, String refreshToken, LocalDateTime refreshTokenExpiresAt) {
    }
}
