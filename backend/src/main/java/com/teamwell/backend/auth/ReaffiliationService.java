package com.teamwell.backend.auth;

import java.time.LocalDateTime;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.account.AuthSessionRepository;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기존 계정 재소속. 퇴사로 소속이 비어 있는 계정의 주인을 확인하고(API-AUTH-015) 새 회사 명부에 연결한다(API-AUTH-016).
 */
@Service
@RequiredArgsConstructor
public class ReaffiliationService {

    /** 이전 소속 전용 코드(AFFILIATION_ALREADY_ACTIVE)는 팀 합의 전이라 INVALID_STATE로 대신한다. */
    private static final String STILL_AFFILIATED_MESSAGE =
            "아직 다른 회사에 소속된 계정입니다. 이전 회사 인사 담당자에게 퇴사 처리를 요청해 주세요.";
    private static final String OPERATOR_MESSAGE = "운영자 계정은 회사에 연결할 수 없습니다.";
    private static final String GOOGLE_NOT_LINKED_MESSAGE =
            "이 Google 계정에 연결된 계정이 없습니다. 회원가입을 다시 진행해 이메일과 비밀번호로 연결해 주세요.";

    private final AuthService authService;
    private final RegistrationService registrationService;
    private final AccountProofTokenProvider accountProofTokenProvider;
    private final AccountRepository accountRepository;
    private final AuthSessionRepository authSessionRepository;

    /**
     * 이메일·비밀번호로 기존 계정의 주인인지 확인하고 재소속에만 쓰는 증표를 준다. 로그인시키지 않는다.
     *
     * @throws BusinessException 401 INVALID_CREDENTIALS: 없는 이메일·틀린 비밀번호·비밀번호 없는 계정(구분하지 않음)
     *                           403 FORBIDDEN: 비활성 계정, 운영자 계정
     *                           409 INVALID_STATE: 이전 회사 소속이 남아 있음
     *                           429 RATE_LIMITED: 여러 번 틀려서 잠긴 이메일(로그인 실패와 함께 센다)
     */
    @Transactional(readOnly = true)
    public ReaffiliationIdentityResponse verifyIdentity(ReaffiliationIdentityRequest request) {
        return issueProof(authService.verifyPassword(request.email(), request.password()));
    }

    /**
     * Google이 확인해 준 사용자(sub)에 연결된 기존 계정에 재소속용 증표를 준다(API-AUTH-004 REAFFILIATION).
     *
     * @throws BusinessException 401 INVALID_CREDENTIALS: 이 Google 계정이 연결된 계정이 없음. 나머지는 verifyIdentity와 같다
     */
    @Transactional(readOnly = true)
    public ReaffiliationIdentityResponse verifyGoogleIdentity(String googleSubject) {
        return issueProof(accountRepository.findByGoogleSubject(googleSubject)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS, GOOGLE_NOT_LINKED_MESSAGE)));
    }

    private ReaffiliationIdentityResponse issueProof(Account account) {
        requireUnaffiliated(account);
        AccountProofTokenProvider.IssuedToken issued = accountProofTokenProvider.createToken(account.getId());
        return new ReaffiliationIdentityResponse(issued.token(), issued.expiresAt());
    }

    /**
     * 기존 계정을 새 회사 명부에 연결한다. 가입 인증·초대 사용 처리까지 한 번에 저장하고, 하나라도 실패하면 모두 되돌린다.
     * 최초 인사 담당자는 바로 로그인시키고, 임직원은 로그인 화면에서 다시 로그인한다.
     *
     * @throws BusinessException 401 AUTH_REQUIRED: 두 증표 중 하나가 만료·위조·이미 사용됨
     *                           403 FORBIDDEN: 비활성 계정, 운영자 계정
     *                           409 INVALID_STATE: 그 사이 다른 회사에 연결됨, 퇴사했거나 명부 정보가 비어 있음
     *                           409 DUPLICATE_RESOURCE: 새 명부에 이미 다른 계정이 연결됨
     *                           400 VALIDATION_FAILED: 최초 인사 담당자의 명부 정보 누락
     */
    @Transactional
    public ReaffiliationResult reaffiliate(ReaffiliationRequest request) {
        Long accountId = accountProofTokenProvider.parse(request.accountProofToken());
        RegistrationResponse registered = registrationService.complete(request.signupToken(), request.profile(),
                (employee, role, now) -> connect(accountId, employee, role));

        AuthService.LoginResult login = null;
        if (registered.registrationType() == RegistrationType.FIRST_COMPANY_ADMIN) {
            login = authService.startSession(accountRepository.getReferenceById(accountId));
        }
        return new ReaffiliationResult(
                new ReaffiliationResponse(registered.accountId(), registered.role(), registered.registrationType(),
                        login == null, login == null ? null : login.response()),
                login);
    }

    private Account connect(Long accountId, Employee employee, AccountRole role) {
        // 계정 행을 잠가, 같은 계정을 두 회사에 동시에 연결하는 요청을 하나씩 처리한다.
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(AccountProofTokenProvider::invalidToken);
        requireUnaffiliated(account);
        account.reaffiliate(employee, role);
        // 이전 회사에서 쓰던 로그인이 남아 있으면 소속이 생기면서 다시 살아나므로 모두 끊는다.
        authSessionRepository.revokeAllByAccountId(accountId, LocalDateTime.now());
        return account;
    }

    /** 본인 확인을 통과한 다음에만 부른다. 확인 전에 상태를 알려 주면 남이 재직 여부를 알아낼 수 있다. */
    private void requireUnaffiliated(Account account) {
        if (account.getDisabledAt() != null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, AuthService.DISABLED_ACCOUNT_MESSAGE);
        }
        if (account.getRole() == AccountRole.OPERATOR) {
            throw new BusinessException(ErrorCode.FORBIDDEN, OPERATOR_MESSAGE);
        }
        if (account.getEmployee() != null) {
            throw new BusinessException(ErrorCode.INVALID_STATE, STILL_AFFILIATED_MESSAGE);
        }
    }

    /** 연결 결과. login은 최초 인사 담당자일 때만 있고 Refresh Token 쿠키를 만드는 데 쓴다. API 응답 DTO가 아니다. */
    public record ReaffiliationResult(ReaffiliationResponse response, AuthService.LoginResult login) {
    }
}
