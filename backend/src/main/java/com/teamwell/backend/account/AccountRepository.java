package com.teamwell.backend.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {

    /** 이메일은 소문자로 저장되므로 호출 전에 같은 방식으로 정규화해서 넘긴다. */
    Optional<Account> findByEmail(String email);

    Optional<Account> findByGoogleSubject(String googleSubject);
}
