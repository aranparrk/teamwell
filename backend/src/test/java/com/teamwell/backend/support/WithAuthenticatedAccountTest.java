package com.teamwell.backend.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthenticatedAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * 테스트용 가짜 로그인(@WithAuthenticatedAccount)이 실제 필터와 같은 로그인 상태를 만드는지 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class WithAuthenticatedAccountTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    @WithAuthenticatedAccount(accountId = 3L, role = AccountRole.HEALTH_MANAGER, sessionId = 7L)
    @DisplayName("UT-BE-COMMON-009 가짜 로그인을 붙이면 그 계정·역할로 로그인한 상태가 된다")
    void createsAuthenticatedAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        assertThat(authentication.getPrincipal())
                .isEqualTo(new AuthenticatedAccount(3L, 7L, AccountRole.HEALTH_MANAGER));
        assertThat(authentication.getAuthorities())
                .extracting(Object::toString)
                .containsExactly("ROLE_HEALTH_MANAGER");
    }

    @Test
    @WithAuthenticatedAccount(role = AccountRole.EMPLOYEE)
    @DisplayName("UT-BE-COMMON-010 가짜 로그인 역할이 맞지 않으면 운영자 주소는 403이다")
    void roleCheckUsesFakeLogin() {
        assertThat(mvc.get().uri("/api/v1/ops/anything")).hasStatus(HttpStatus.FORBIDDEN);
    }
}
