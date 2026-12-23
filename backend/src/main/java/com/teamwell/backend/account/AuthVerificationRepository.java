package com.teamwell.backend.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthVerificationRepository extends JpaRepository<AuthVerification, Long> {

    /** 이 임직원이 같은 이유로 가장 최근에 시작한 인증을 찾는다. */
    Optional<AuthVerification> findFirstByEmployeeIdAndPurposeOrderByIdDesc(
            Long employeeId, VerificationPurpose purpose);
}
