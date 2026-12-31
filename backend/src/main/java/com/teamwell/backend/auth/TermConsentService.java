package com.teamwell.backend.auth;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.account.AccountTermConsent;
import com.teamwell.backend.account.AccountTermConsentRepository;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인한 본인의 약관 동의 현황 조회(API-AUTH-021)와 재동의(API-AUTH-022).
 * 이전 버전에 동의한 기록은 지우지 않고 이력으로 남긴다.
 */
@Service
@RequiredArgsConstructor
public class TermConsentService {

    private static final String INVALID_CONSENT_MESSAGE = "약관 동의 내용을 확인해 주세요.";
    private static final String TERMS_CHANGED_MESSAGE = "약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요.";

    private final AuthService authService;
    private final TermCatalog termCatalog;
    private final AccountRepository accountRepository;
    private final AccountTermConsentRepository consentRepository;

    /**
     * 지금 유효한 약관마다 본인이 그 버전에 동의했는지 조회한다. 이전 버전 동의는 동의로 보지 않는다.
     *
     * @param principal Access Token을 검사한 결과. 이 계정의 기록만 본다
     * @throws BusinessException 401 AUTH_REQUIRED: 폐기·만료된 세션
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     */
    @Transactional(readOnly = true)
    public TermConsentStatusResponse getStatus(AuthenticatedAccount principal) {
        Account account = authService.requireCurrentAccount(principal);
        List<TermCatalog.Term> terms = termCatalog.getTerms();
        Map<AccountTermConsent.Key, AccountTermConsent> agreed = findAgreed(terms.stream()
                .map(term -> new AccountTermConsent.Key(account.getId(), term.code(), term.version()))
                .toList());

        return TermConsentStatusResponse.from(terms.stream()
                .map(term -> {
                    AccountTermConsent consent = agreed.get(
                            new AccountTermConsent.Key(account.getId(), term.code(), term.version()));
                    return new TermConsentStatusResponse.Item(
                            term.code(), term.version(), term.title(), term.required(), consent != null,
                            consent == null ? null : consent.getAgreedAt().toInstant(ZoneOffset.UTC));
                })
                .toList());
    }

    /**
     * 본인이 동의한 약관을 기록한다. 하나라도 잘못되면 아무것도 저장하지 않는다.
     * 이미 동의한 약관은 처음 동의한 시각을 그대로 둔다.
     *
     * @throws BusinessException 400 VALIDATION_FAILED: 없는 약관, 같은 약관 중복
     *                           401 AUTH_REQUIRED: 폐기·만료된 세션
     *                           403 FORBIDDEN: 비활성 계정, 또는 운영자가 아닌데 현재 소속이 없음
     *                           409 CONSENT_VERSION_MISMATCH: 지금 버전이 아닌 약관에 동의함
     */
    @Transactional
    public TermConsentResponse agree(AuthenticatedAccount principal, TermConsentRequest request) {
        // 계정 행을 먼저 잠근다. 동의 버튼이 동시에 두 번 눌려도 뒤 요청은 앞 요청이 저장한 기록을 보게 된다.
        accountRepository.findByIdForUpdate(principal.accountId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
        Account account = authService.requireCurrentAccount(principal);
        checkConsents(request.consents());

        List<AccountTermConsent.Key> keys = request.consents().stream()
                .map(consent -> new AccountTermConsent.Key(
                        account.getId(), consent.termCode(), consent.termVersion()))
                .toList();
        Map<AccountTermConsent.Key, AccountTermConsent> agreed = findAgreed(keys);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        consentRepository.saveAll(keys.stream()
                        .filter(key -> !agreed.containsKey(key))
                        .map(key -> AccountTermConsent.create(
                                key.accountId(), key.termCode(), key.termVersion(), now))
                        .toList())
                .forEach(saved -> agreed.put(saved.getId(), saved));

        return TermConsentResponse.from(keys.stream().map(agreed::get).toList());
    }

    /** 보낸 약관이 모두 지금 있는 약관이고 버전도 맞는지 확인한다. */
    private void checkConsents(List<RegistrationRequest.TermConsent> consents) {
        Map<String, String> currentVersions = termCatalog.getTerms().stream()
                .collect(Collectors.toMap(TermCatalog.Term::code, TermCatalog.Term::version));
        Set<String> checkedCodes = new HashSet<>();
        for (RegistrationRequest.TermConsent consent : consents) {
            if (!currentVersions.containsKey(consent.termCode()) || !checkedCodes.add(consent.termCode())) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, INVALID_CONSENT_MESSAGE);
            }
        }
        for (RegistrationRequest.TermConsent consent : consents) {
            if (!currentVersions.get(consent.termCode()).equals(consent.termVersion())) {
                throw new BusinessException(ErrorCode.CONSENT_VERSION_MISMATCH, TERMS_CHANGED_MESSAGE);
            }
        }
    }

    private Map<AccountTermConsent.Key, AccountTermConsent> findAgreed(List<AccountTermConsent.Key> keys) {
        return consentRepository.findAllById(keys).stream()
                .collect(Collectors.toMap(AccountTermConsent::getId, Function.identity()));
    }
}
