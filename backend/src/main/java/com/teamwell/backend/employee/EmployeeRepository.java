package com.teamwell.backend.employee;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /** 기업별 임직원 명부를 이름·사번 검색과 재직 상태 조건으로 조회한다. */
    @EntityGraph(attributePaths = "company")
    @Query("""
            SELECT e FROM Employee e
            WHERE e.company.id = :companyId
              AND (:keyword IS NULL OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(e.employeeNo) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:active IS NULL OR (:active = TRUE AND e.endedAt IS NULL)
                   OR (:active = FALSE AND e.endedAt IS NOT NULL))
              AND (:attendanceStatus IS NULL OR EXISTS (
                  SELECT a.id FROM ExamAssignment a
                  WHERE a.employee = e AND a.examYear = :examYear
                    AND a.examType = :examType AND a.roundNo = 1
                    AND a.attendanceStatus = :attendanceStatus))
            ORDER BY e.employeeNo ASC, e.id ASC
            """)
    Page<Employee> searchByCompanyId(@Param("companyId") Long companyId,
            @Param("keyword") String keyword, @Param("active") Boolean active,
            @Param("attendanceStatus") AttendanceStatus attendanceStatus,
            @Param("examYear") Short examYear, @Param("examType") ExamType examType, Pageable pageable);

    /** 기업 안에서 한 임직원의 상세 정보나 수정 대상을 찾는다. */
    Optional<Employee> findByIdAndCompanyId(Long id, Long companyId);

    /** 퇴사 처리 중 같은 임직원에 대한 소속 변경을 막는다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id AND e.company.id = :companyId")
    Optional<Employee> findByIdAndCompanyIdForUpdate(@Param("id") Long id, @Param("companyId") Long companyId);

    /** 기업 안에서 현재 소속(퇴사 전)인 사번 한 명을 찾는다. */
    Optional<Employee> findByCompanyIdAndEmployeeNoAndEndedAtIsNull(Long companyId, String employeeNo);

    @Query("SELECT e.employeeNo FROM Employee e WHERE e.company.id = :companyId "
            + "AND e.endedAt IS NULL AND e.employeeNo IN :employeeNos")
    List<String> findActiveEmployeeNosByCompanyId(@Param("companyId") Long companyId,
            @Param("employeeNos") Collection<String> employeeNos);

    /** 대상 지정 요청 간 중복 생성 방지를 위해 기업 재직 직원을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.company.id = :companyId AND e.endedAt IS NULL "
            + "AND e.id IN :employeeIds ORDER BY e.id")
    List<Employee> findAllForRegularAssignment(@Param("companyId") Long companyId,
            @Param("employeeIds") Collection<Long> employeeIds);

    /** 기업 안에 같은 사번의 다른 현재 임직원이 있는지 확인한다. */
    boolean existsByCompanyIdAndEmployeeNoAndEndedAtIsNullAndIdNot(
            Long companyId, String employeeNo, Long id);

    /**
     * 명부 한 행을 찾고 트랜잭션이 끝날 때까지 잠근다(SELECT ... FOR UPDATE).
     * 같은 사람의 인증번호 요청이 동시에 오면 하나씩 차례로 처리하려고 쓴다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.id = :id")
    Optional<Employee> findByIdForUpdate(Long id);
}
