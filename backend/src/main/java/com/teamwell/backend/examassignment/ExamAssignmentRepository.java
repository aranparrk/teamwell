package com.teamwell.backend.examassignment;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

import com.teamwell.backend.examsubmission.AttendanceStatus;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, Long> {

    @Query("""
            SELECT a FROM ExamAssignment a
            WHERE a.employee.id IN :employeeIds
              AND a.examYear = :examYear AND a.examType = :examType AND a.roundNo = 1
            """)
    List<ExamAssignment> findRegularAssignments(@Param("employeeIds") List<Long> employeeIds,
            @Param("examYear") Short examYear, @Param("examType") ExamType examType);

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

    /**
     * {@link #findByIdAndEmployeeId}와 같은 일정을 행 잠금(SELECT ... FOR UPDATE)으로 읽는다.
     * 같은 일정에 결과지를 동시에 내도 한 요청씩 차례로 처리된다(API-EMP-005).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAssignment a WHERE a.id = :id AND a.employee.id = :employeeId")
    Optional<ExamAssignment> findMineForUpdate(@Param("id") Long id, @Param("employeeId") Long employeeId);

    /**
     * 본인 일정에 검진일을 적고 수검 확인 대기로 바꾼다(API-EMP-004).
     * 상태를 UPDATE 조건에 넣어, 그사이 인사 담당자가 완료·제외로 확정한 일정을 되돌리지 않는다.
     *
     * @return 바뀐 건수. 본인 일정이 아니거나 이미 완료·제외된 일정이면 0
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ExamAssignment a
            SET a.reportedExamOn = :examinedOn,
                a.attendanceStatus = com.teamwell.backend.examsubmission.AttendanceStatus.PENDING_CONFIRMATION
            WHERE a.id = :id AND a.employee.id = :employeeId
              AND a.attendanceStatus IN (
                  com.teamwell.backend.examsubmission.AttendanceStatus.NOT_EXAMINED,
                  com.teamwell.backend.examsubmission.AttendanceStatus.PENDING_CONFIRMATION)
            """)
    int reportExamDate(@Param("id") Long id, @Param("employeeId") Long employeeId,
            @Param("examinedOn") LocalDate examinedOn);
}
