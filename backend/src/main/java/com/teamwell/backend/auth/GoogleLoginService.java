package com.teamwell.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Google 인증의 시작(API-AUTH-002), 콜백(003), 결과 교환(004)을 처리한다.
 * <p>
 * 시작할 때 만든 요청은 서버에 보관하고 열쇠만 브라우저 쿠키로 준다. 콜백은 결과를 다시 보관하고 화면으로 돌려보내며,
 * 화면이 결과를 받아 갈 때 로그인·가입 준비·재소속 본인 확인·연결을 한다. 토큰과 개인정보가 주소(URL)에 남지 않게 하려는 순서다.
 */
@Service
public class GoogleLoginService {

    private static final Logger log = LoggerFactory.getLogger(GoogleLoginService.class);

    /** 사용자가 Google 화면에서 취소했을 때 Google이 주는 값 */
    private static final String CANCELLED_ERROR = "access_denied";

    private static final String INVALID_RESULT_MESSAGE = "Google 인증이 만료되었습니다. 처음부터 다시 진행해 주세요.";
    private static final String PASSWORD_REQUIRED_MESSAGE = "현재 비밀번호를 입력해 주세요.";
    private static final String ALREADY_LINKED_MESSAGE = "이미 Google 계정이 연결되어 있습니다.";
    private static final String LINKED_TO_OTHER_MESSAGE = "다른 계정에 이미 연결된 Google 계정입니다.";

    private final GoogleOAuthClient googleOAuthClient;
    private final GoogleProofTokenProvider googleProofTokenProvider;
    private final SignupTokenProvider signupTokenProvider;
    private final AuthService authService;
    private final CurrentPasswordVerifier currentPasswordVerifier;
    private final ReaffiliationService reaffiliationService;
    private final AccountRepository accountRepository;
    private final OneTimeStore<Flow> flows;
    private final OneTimeStore<Result> results;
    private final RequestCounter startCounter;

    public GoogleLoginService(GoogleOAuthClient googleOAuthClient, GoogleProofTokenProvider googleProofTokenProvider,
            SignupTokenProvider signupTokenProvider, AuthService authService,
            CurrentPasswordVerifier currentPasswordVerifier, ReaffiliationService reaffiliationService,
            AccountRepository accountRepository,
            @Value("${teamwell.auth.google.flow-expiration}") Duration flowExpiration,
            @Value("${teamwell.auth.google.result-expiration}") Duration resultExpiration,
            @Value("${teamwell.auth.google.max-starts-per-ip}") int maxStartsPerIp,
            @Value("${teamwell.auth.google.start-window}") Duration startWindow) {
        this.googleOAuthClient = googleOAuthClient;
        this.googleProofTokenProvider = googleProofTokenProvider;
        this.signupTokenProvider = signupTokenProvider;
        this.authService = authService;
        this.currentPasswordVerifier = currentPasswordVerifier;
        this.reaffiliationService = reaffiliationService;
        this.accountRepository = accountRepository;
        Clock clock = Clock.systemUTC();
        this.flows = new OneTimeStore<>(flowExpiration, clock);
        this.results = new OneTimeStore<>(resultExpiration, clock);
        this.startCounter = new RequestCounter(maxStartsPerIp, startWindow, clock);
    }

    /**
     * 목적에 맞는 사람인지 확인하고 Google 주소를 만든다.
     *
     * @param principal Access Token을 검사한 결과. LINK에서만 쓰며 로그인하지 않았으면 null
     * @throws BusinessException 400 VALIDATION_FAILED: 연결인데 현재 비밀번호가 비어 있음
     *                           401 AUTH_REQUIRED: 가입 증표가 만료·위조됨, 연결인데 로그인하지 않음
     *                           401 INVALID_CREDENTIALS: 연결인데 현재 비밀번호가 틀림
     *                           409 INVALID_STATE: 이미 Google이 연결된 계정
     *                           429 RATE_LIMITED: 같은 IP에서 너무 많이 시작함, 비밀번호를 여러 번 틀림
     *                           503 SERVICE_UNAVAILABLE: 서버에 Google 설정이 없음
     */
    @Transactional(readOnly = true)
    public StartResult start(AuthenticatedAccount principal, GoogleAuthorizationRequest request,
            HttpServletRequest httpRequest) {
        // TODO(#60): 배포에서 nginx를 거치면 모두 nginx IP로 보인다. 배포 설정에서 실제 IP를 넘겨받게 한다.
        startCounter.add(httpRequest.getRemoteAddr());
        OAuth2AuthorizationRequest authorizationRequest = googleOAuthClient.createAuthorizationRequest(httpRequest);

        Flow flow = switch (request.purpose()) {
            case LOGIN -> new Flow(GooglePurpose.LOGIN, authorizationRequest, null, null);
            case SIGNUP, REAFFILIATION ->
                    new Flow(request.purpose(), authorizationRequest, null, createSignupDraft(request));
            case LINK -> {
                checkLinkable(principal, request.currentPassword());
                yield new Flow(GooglePurpose.LINK, authorizationRequest, principal, null);
            }
        };
        OneTimeStore.Stored stored = flows.put(flow);
        return new StartResult(
                new GoogleAuthorizationResponse(authorizationRequest.getAuthorizationRequestUri(), stored.expiresAt()),
                stored.key());
    }

    private SignupDraft createSignupDraft(GoogleAuthorizationRequest request) {
        SignupTokenProvider.VerifiedToken token = signupTokenProvider.parse(request.signupToken());
        RegistrationType type = token.invitationId() != null
                ? RegistrationType.FIRST_COMPANY_ADMIN : RegistrationType.EMPLOYEE;
        // 약관과 명부 정보는 보관만 하고, 맞는지는 가입·재소속할 때(API-AUTH-014·016) 확인한다.
        return new SignupDraft(request.signupToken(), type, request.consents(), request.profile());
    }

    /** 로그인된 화면을 잠깐 쓴 다른 사람이 자기 Google을 연결해 두지 못하게 현재 비밀번호를 다시 확인한다. */
    private void checkLinkable(AuthenticatedAccount principal, String currentPassword) {
        if (principal == null) {
            throw new BusinessException(ErrorCode.AUTH_REQUIRED);
        }
        Account account = authService.requireCurrentAccount(principal);
        // Google 전용 계정은 이미 연결된 상태라 여기서 걸린다. 아래로 내려가면 비밀번호가 반드시 있다(DB CHECK 제약).
        if (account.getGoogleSubject() != null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, ALREADY_LINKED_MESSAGE);
        }
        if (!StringUtils.hasLength(currentPassword)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, PASSWORD_REQUIRED_MESSAGE);
        }
        currentPasswordVerifier.verify(account, currentPassword);
    }

    /**
     * Google이 돌려보낸 요청을 확인하고 결과를 보관한다. 계정은 바꾸지 않는다.
     *
     * @param flowKey 시작할 때 이 브라우저에 준 쿠키 값
     * @return 결과를 꺼낼 열쇠. 우리가 시작한 요청이 아니거나 만료됐으면 비어 있다
     */
    public Optional<String> handleCallback(String flowKey, String code, String state, String error) {
        // 쿠키는 이 브라우저가 시작했다는 증거고, state는 Google에 다녀온 그 요청이라는 증거다. 둘 다 맞아야 한다.
        return flows.take(flowKey)
                .filter(flow -> flow.authorizationRequest().getState().equals(state))
                .map(flow -> results.put(authenticate(flow, code, state, error)).key());
    }

    private Result authenticate(Flow flow, String code, String state, String error) {
        if (CANCELLED_ERROR.equals(error)) {
            return new Result(flow, GoogleExchangeStatus.CANCELLED, null);
        }
        if (!StringUtils.hasText(code)) {
            log.warn("Google 인증 실패: 코드 없이 돌아옴");
            return new Result(flow, GoogleExchangeStatus.FAILED, null);
        }
        try {
            return new Result(flow, null, googleOAuthClient.authenticate(flow.authorizationRequest(), code, state));
        } catch (OAuth2AuthenticationException e) {
            // 실패는 결과로 화면에 알린다. 코드·토큰이 섞일 수 있는 상세 문구는 빼고 오류 코드만 남긴다.
            log.warn("Google 인증 실패: {}", e.getError().getErrorCode());
            return new Result(flow, GoogleExchangeStatus.FAILED, null);
        }
    }

    /**
     * 보관한 결과를 한 번만 꺼내 목적대로 처리한다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 없는·만료된·이미 쓴 결과, 연결 중에 로그아웃함
     *                           401 INVALID_CREDENTIALS: 로그인·재소속인데 이 Google이 연결된 계정이 없음
     *                           403 FORBIDDEN: 비활성 계정, 로그인인데 현재 소속이 없음, 재소속인데 운영자 계정
     *                           409 DUPLICATE_RESOURCE: 다른 계정에 이미 연결된 Google
     *                           409 INVALID_STATE: 이미 다른 Google이 연결된 계정, 재소속인데 이전 소속이 남아 있음
     */
    @Transactional
    public ExchangeResult exchange(String resultKey) {
        Result result = results.take(resultKey)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED, INVALID_RESULT_MESSAGE));
        Flow flow = result.flow();

        if (flow.signupDraft() != null) {
            return new ExchangeResult(toSignupResponse(result), null);
        }
        if (result.failure() != null) {
            return new ExchangeResult(GoogleExchangeResponse.of(result.failure(), flow.purpose()), null);
        }
        if (flow.purpose() == GooglePurpose.LINK) {
            link(flow.principal(), result.identity().subject());
            return new ExchangeResult(
                    GoogleExchangeResponse.of(GoogleExchangeStatus.LINKED, GooglePurpose.LINK), null);
        }
        AuthService.LoginResult login = authService.loginWithGoogle(result.identity().subject());
        return new ExchangeResult(GoogleExchangeResponse.authenticated(login.response()), login);
    }

    /** 취소·실패해도 문자 인증부터 다시 하지 않도록 시작할 때 맡긴 값을 함께 돌려준다. */
    private GoogleExchangeResponse toSignupResponse(Result result) {
        SignupDraft draft = result.flow().signupDraft();
        GooglePurpose purpose = result.flow().purpose();
        GoogleExchangeStatus status = result.failure();
        String googleProofToken = null;
        String accountProofToken = null;
        if (status == null && purpose == GooglePurpose.SIGNUP) {
            status = GoogleExchangeStatus.SIGNUP_VERIFIED;
            googleProofToken = googleProofTokenProvider.createToken(result.identity(), draft.signupToken());
        } else if (status == null) {
            status = GoogleExchangeStatus.REAFFILIATION_VERIFIED;
            accountProofToken = reaffiliationService.verifyGoogleIdentity(result.identity().subject())
                    .accountProofToken();
        }
        return new GoogleExchangeResponse(
                status,
                purpose,
                null,
                draft.signupToken(),
                draft.registrationType(),
                draft.consents(),
                draft.profile(),
                googleProofToken,
                accountProofToken);
    }

    private void link(AuthenticatedAccount principal, String googleSubject) {
        // 계정 행을 먼저 잠가 동시에 두 번 연결하는 요청을 하나씩 처리한다.
        accountRepository.findByIdForUpdate(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        // Google에 다녀오는 사이에 로그아웃했거나 퇴사 처리됐을 수 있어 다시 확인한다.
        Account account = authService.requireCurrentAccount(principal);
        if (googleSubject.equals(account.getGoogleSubject())) {
            return;
        }
        if (account.getGoogleSubject() != null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, ALREADY_LINKED_MESSAGE);
        }
        if (accountRepository.findByGoogleSubject(googleSubject).isPresent()) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, LINKED_TO_OTHER_MESSAGE);
        }
        account.linkGoogle(googleSubject);
        try {
            accountRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // 위 확인과 저장 사이에 다른 계정이 같은 Google을 먼저 연결하면 DB의 UNIQUE가 막는다.
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, LINKED_TO_OTHER_MESSAGE);
        }
    }

    /** 시작 결과. flowKey는 쿠키로만 내려준다. API 응답 DTO가 아니다. */
    public record StartResult(GoogleAuthorizationResponse response, String flowKey) {
    }

    /** 교환 결과. login은 로그인일 때만 있고 Refresh Token 쿠키를 만드는 데 쓴다. API 응답 DTO가 아니다. */
    public record ExchangeResult(GoogleExchangeResponse response, AuthService.LoginResult login) {
    }

    /** Google에 다녀오는 동안 보관하는 값. principal은 LINK, signupDraft는 SIGNUP·REAFFILIATION에만 있다. */
    private record Flow(GooglePurpose purpose, OAuth2AuthorizationRequest authorizationRequest,
            AuthenticatedAccount principal, SignupDraft signupDraft) {
    }

    private record SignupDraft(String signupToken, RegistrationType registrationType,
            List<RegistrationRequest.TermConsent> consents, RegistrationRequest.SignupProfile profile) {
    }

    /** 콜백 결과. 성공이면 identity가, 취소·실패면 failure가 있다. */
    private record Result(Flow flow, GoogleExchangeStatus failure, GoogleIdentity identity) {
    }
}
