package com.teamwell.backend.account;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, Long> {

    /** 이메일은 소문자로 저장되므로 호출 전에 같은 방식으로 정규화해서 넘긴다. */
    Optional<Account> findByEmail(String email);

    /** 계정 번호로 한 행을 찾고 트랜잭션이 끝날 때까지 잠근다. 같은 계정의 비밀번호 변경·Google 연결을 하나씩 처리하려고 쓴다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(Long id);

    /** 계정 한 행을 찾고 트랜잭션이 끝날 때까지 잠근다. 같은 계정의 비밀번호 재설정을 하나씩 처리하려고 쓴다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.email = :email")
    Optional<Account> findByEmailForUpdate(String email);

    /**
     * 본인 인증 증표로 대상 계정을 찾고 잠근다. 가입 인증처럼 계정이 없는 증표면 빈 값이다.
     * 재설정 요청과 같은 순서(계정 → 인증)로 잠가야 서로 기다리며 멈추지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT a FROM Account a
            WHERE a.id = (SELECT v.account.id FROM AuthVerification v WHERE v.tokenHash = :tokenHash)
            """)
    Optional<Account> findByVerificationTokenHashForUpdate(byte[] tokenHash);

    Optional<Account> findByGoogleSubject(String googleSubject);

    /** 명부 한 행에 이미 계정이 연결되어 있는지 확인한다. */
    boolean existsByEmployeeId(Long employeeId);

    /** 임직원 목록에 계정 가입 여부와 역할을 함께 표시한다. */
    @EntityGraph(attributePaths = "employee")
    List<Account> findAllByEmployeeIdIn(Collection<Long> employeeIds);

    /** 이 계정 말고 같은 기업에 재직 중이고 비활성이 아닌 보건 담당자가 있는지 확인한다. */
    @Query("SELECT COUNT(a) > 0 FROM Account a JOIN a.employee e "
            + "WHERE a.role = com.teamwell.backend.account.AccountRole.HEALTH_MANAGER "
            + "AND a.disabledAt IS NULL AND e.company.id = :companyId AND e.endedAt IS NULL AND a.id <> :accountId")
    boolean existsOtherHealthManager(@org.springframework.data.repository.query.Param("companyId") Long companyId,
            @org.springframework.data.repository.query.Param("accountId") Long accountId);

    /** 퇴사할 임직원 계정을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "employee")
    @Query("SELECT a FROM Account a WHERE a.employee.id = :employeeId")
    Optional<Account> findByEmployeeIdForUpdate(@org.springframework.data.repository.query.Param("employeeId") Long employeeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a JOIN FETCH a.employee e WHERE a.role = com.teamwell.backend.account.AccountRole.COMPANY_ADMIN AND e.company.id = :companyId AND e.endedAt IS NULL ORDER BY a.id")
    List<Account> lockCompanyAdmins(@org.springframework.data.repository.query.Param("companyId") Long companyId);

    /** 비활성 계정을 제외하고 같은 기업의 현재 인사 담당자를 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a JOIN FETCH a.employee e "
            + "WHERE a.role = com.teamwell.backend.account.AccountRole.COMPANY_ADMIN "
            + "AND a.disabledAt IS NULL AND e.company.id = :companyId AND e.endedAt IS NULL ORDER BY a.id")
    List<Account> lockActiveCompanyAdmins(@org.springframework.data.repository.query.Param("companyId") Long companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"employee", "employee.company"})
    @Query("SELECT a FROM Account a WHERE a.id = :accountId")
    Optional<Account> findByIdForRoleChange(@org.springframework.data.repository.query.Param("accountId") Long accountId);

}
