package com.teamwell.backend.employee;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /** 기업 안에서 현재 소속(퇴사 전)인 사번 한 명을 찾는다. */
    Optional<Employee> findByCompanyIdAndEmployeeNoAndEndedAtIsNull(Long companyId, String employeeNo);
}
