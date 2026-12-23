package com.teamwell.backend.employee;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /** 기업 안에서 현재 소속(퇴사 전)인 사번 한 명을 찾는다. */
    Optional<Employee> findByCompanyIdAndEmployeeNoAndEndedAtIsNull(Long companyId, String employeeNo);

    /**
     * 명부 한 행을 찾고 트랜잭션이 끝날 때까지 잠근다(SELECT ... FOR UPDATE).
     * 같은 사람의 인증번호 요청이 동시에 오면 하나씩 차례로 처리하려고 쓴다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id")
    Optional<Employee> findByIdForUpdate(Long id);
}
