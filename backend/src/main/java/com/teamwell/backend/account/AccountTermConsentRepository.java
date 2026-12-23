package com.teamwell.backend.account;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountTermConsentRepository extends JpaRepository<AccountTermConsent, AccountTermConsent.Key> {
}
