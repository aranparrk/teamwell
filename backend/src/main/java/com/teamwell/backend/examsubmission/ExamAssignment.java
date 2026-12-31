package com.teamwell.backend.examsubmission;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.teamwell.backend.employee.Employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 검진 대상 지정 한 건(exam_assignments). 결과지 조회와 임직원 본인의 검진 일정 조회가 함께 쓴다.
 */
@Entity
@Table(name = "exam_assignments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    // DB 칸이 SMALLINT UNSIGNED라 Short로 받는다(스키마 검사에서 INTEGER와 달라 실패한다).
    @Column(name = "exam_year", nullable = false)
    private Short examYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_type", nullable = false)
    private ExamType examType;

    @Column(name = "round_no", nullable = false)
    private Short roundNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false)
    private AttendanceStatus attendanceStatus;

    // 추가검진을 요청한 사후관리 건의 ID. 정기검진은 null이다.
    @Column(name = "source_follow_up_case_id")
    private Long sourceFollowUpCaseId;

    @Column(name = "scheduled_on")
    private LocalDate scheduledOn;

    @Column(name = "due_on")
    private LocalDate dueOn;

    // 임직원이 신고한 검진일
    @Column(name = "reported_exam_on")
    private LocalDate reportedExamOn;

    // 수검 완료로 확정된 시각(UTC). 수검 상태가 COMPLETED일 때만 값이 있다(DB CHECK 제약).
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** 기업 명부에 새로 등록된 임직원의 해당 연도 정기검진 대상을 만든다. */
    public static ExamAssignment createRegular(Employee employee, short examYear) {
        ExamAssignment assignment = new ExamAssignment();
        assignment.employee = employee;
        assignment.examYear = examYear;
        assignment.examType = ExamType.REGULAR;
        assignment.roundNo = (short) 1;
        assignment.attendanceStatus = AttendanceStatus.NOT_EXAMINED;
        return assignment;
    }

    /** 기업 인사 담당자가 정기검진 마감일을 변경합니다. */
    public void changeDueOn(LocalDate dueOn) {
        this.dueOn = dueOn;
    }

    /** 기업 인사 담당자가 정기검진 수검 상태를 확정합니다. */
    public void confirmAttendance(AttendanceStatus attendanceStatus, LocalDateTime confirmedAt) {
        this.attendanceStatus = attendanceStatus;
        this.completedAt = attendanceStatus == AttendanceStatus.COMPLETED ? confirmedAt : null;
    }
}
