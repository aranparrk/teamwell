package com.teamwell.backend.examassignment;

import java.util.Optional;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, Long> {

    /** 직원 한 명의 검진 일정. 조건 값이 null이면 그 조건은 걸지 않는다. */
    @Query("""
            SELECT a FROM ExamAssignment a
            WHERE a.employee.id = :employeeId
              AND (:examYear IS NULL OR a.examYear = :examYear)
              AND (:examType IS NULL OR a.examType = :examType)
              AND (:attendanceStatus IS NULL OR a.attendanceStatus = :attendanceStatus)
            """)
    Page<ExamAssignment> findByEmployee(@Param("employeeId") Long employeeId,
            @Param("examYear") Short examYear,
            @Param("examType") ExamType examType,
            @Param("attendanceStatus") AttendanceStatus attendanceStatus,
            Pageable pageable);

    /** 직원 본인의 검진 일정 한 건. 없거나 다른 직원의 일정이면 비어 있다. */
    Optional<ExamAssignment> findByIdAndEmployeeId(Long id, Long employeeId);
}
