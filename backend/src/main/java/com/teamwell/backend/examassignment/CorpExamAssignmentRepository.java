package com.teamwell.backend.examassignment;

import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CorpExamAssignmentRepository extends JpaRepository<ExamAssignment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAssignment a JOIN FETCH a.employee e WHERE e.company.id = :companyId "
            + "AND e.endedAt IS NULL AND a.examYear = :examYear AND a.examType = :examType "
            + "AND a.roundNo = 1 AND e.id IN :employeeIds ORDER BY e.employeeNo, e.id")
    List<ExamAssignment> findRegularForEmployees(@Param("companyId") Long companyId,
            @Param("examYear") Short examYear, @Param("examType") ExamType examType,
            @Param("employeeIds") java.util.Collection<Long> employeeIds);

    @Query("SELECT a FROM ExamAssignment a JOIN FETCH a.employee e WHERE e.company.id = :companyId "
            + "AND e.endedAt IS NULL AND a.examYear = :examYear AND a.examType = :examType "
            + "AND a.roundNo = 1 AND (:keyword IS NULL OR LOWER(e.name) LIKE LOWER(CONCAT('%', :keyword, '%')) "
            + "OR LOWER(e.employeeNo) LIKE LOWER(CONCAT('%', :keyword, '%'))) "
            + "ORDER BY e.employeeNo, e.id")
    List<ExamAssignment> searchRegularByCompany(@Param("companyId") Long companyId,
            @Param("examYear") Short examYear, @Param("examType") ExamType examType,
            @Param("keyword") String keyword);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAssignment a JOIN FETCH a.employee e WHERE e.company.id = :companyId "
            + "AND e.endedAt IS NULL AND a.examYear = :examYear AND a.examType = :examType "
            + "AND a.roundNo = 1 ORDER BY e.employeeNo, e.id")
    List<ExamAssignment> findRegularForCompanyYearForUpdate(@Param("companyId") Long companyId,
            @Param("examYear") Short examYear, @Param("examType") ExamType examType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAssignment a JOIN FETCH a.employee e WHERE a.id = :id AND e.company.id = :companyId AND e.endedAt IS NULL AND a.examType = :examType AND a.roundNo = 1")
    Optional<ExamAssignment> findRegularForUpdate(@Param("id") Long id, @Param("companyId") Long companyId,
            @Param("examType") ExamType examType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAssignment a JOIN FETCH a.employee e WHERE a.id = :id AND e.company.id = :companyId")
    Optional<ExamAssignment> findForAttendanceConfirmation(@Param("id") Long id,
            @Param("companyId") Long companyId);
}
