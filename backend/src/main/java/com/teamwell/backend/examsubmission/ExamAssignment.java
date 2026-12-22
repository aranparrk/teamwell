package com.teamwell.backend.examsubmission;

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
 * 검진 대상 지정 한 건(exam_assignments). 이 작업에서는 결과지 조회에 필요한 칸만 읽는다.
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
}
