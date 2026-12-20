package com.teamwell.backend.dev;

import java.util.Locale;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.account.AccountRepository;
import com.teamwell.backend.auth.JwtTokenProvider;
import com.teamwell.backend.global.error.BusinessException;
import com.teamwell.backend.global.error.ErrorCode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개발용 토큰 발급. 비밀번호 없이 이메일만으로 토큰을 주므로 local 프로필에서만 만든다.
 * <p>
 * 로그인 세션(auth_sessions)을 만들지 않아서 토큰의 sid는 비어 있다.
 * 일반 요청은 서명·만료·역할만 보므로 다른 팀원이 API를 개발할 때 쓰기에는 충분하다.
 */
@Service
@Profile("local")
@Transactional(readOnly = true)
public class DevTokenService {

    private final AccountRepository accountRepository;
    private final JwtTokenProvider jwtTokenProvider;

    public DevTokenService(AccountRepository accountRepository, JwtTokenProvider jwtTokenProvider) {
        this.accountRepository = accountRepository;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * 이메일로 계정을 찾아 Access Token을 만든다.
     *
     * @throws BusinessException 계정이 없으면 404 RESOURCE_NOT_FOUND
     */
    public DevTokenResponse issue(DevTokenRequest request) {
        // DB에는 앞뒤 공백 없이 소문자로 저장되어 있으므로 같은 방식으로 맞춰서 찾는다.
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "해당 이메일의 계정이 없습니다."));
        String accessToken = jwtTokenProvider.createAccessToken(account.getId(), null, account.getRole());
        return new DevTokenResponse(accessToken, account.getId(), account.getRole());
    }
}
