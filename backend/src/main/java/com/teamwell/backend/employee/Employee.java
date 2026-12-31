package com.teamwell.backend.employee;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.teamwell.backend.company.Company;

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
import org.springframework.util.StringUtils;

/**
 * 인사 담당자가 관리하는 임직원 명부 한 행(employees).
 * 퇴사해도 행을 지우지 않고 ended_at을 채운다. 같은 사번으로 재입사하면 새 행이 생긴다.
 */
@Entity
@Table(name = "employees")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "employee_no", nullable = false, length = 50)
    private String employeeNo;

    @Column(nullable = false, length = 100)
    private String name;

    // 일반 임직원 가입·비밀번호 재설정의 SMS 인증 번호
    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    @Column(name = "work_email", length = 254)
    private String workEmail;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    // DB 칸은 VARCHAR(20)이라 columnDefinition으로 맞춘다(지정하지 않으면 Hibernate가 ENUM 칸으로 본다).
    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(20)")
    private Gender gender;

    @Column(length = 100)
    private String department;

    @Column(name = "job_title", length = 100)
    private String jobTitle;

    @Column(name = "joined_on")
    private LocalDate joinedOn;

    // 퇴사 또는 소속 해제 시각. null이면 현재 소속이다.
    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    // active_employee_no는 DB가 계산하는 칸(GENERATED)이라 엔티티에 두지 않는다.

    public boolean isActive() {
        return endedAt == null;
    }

    /** 기업 소속을 요청 즉시 종료한다. */
    public void resign(LocalDateTime endedAt) {
        if (!isActive()) {
            throw new IllegalStateException("이미 퇴사 처리된 임직원입니다.");
        }
        this.endedAt = endedAt;
    }

    /** 가입에 필요한 명부 정보가 모두 채워져 있는지 확인한다. */
    public boolean isProfileComplete() {
        return findMissingProfileFields().isEmpty();
    }

    /** 가입에 필요한데 비어 있는 명부 칸 이름을 찾는다. 이름·사번은 DB에서 필수라 보지 않는다. */
    public List<String> findMissingProfileFields() {
        List<String> missingFields = new ArrayList<>();
        if (!StringUtils.hasText(phoneNumber)) {
            missingFields.add("phoneNumber");
        }
        if (birthDate == null) {
            missingFields.add("birthDate");
        }
        if (gender == null) {
            missingFields.add("gender");
        }
        if (!StringUtils.hasText(department)) {
            missingFields.add("department");
        }
        if (!StringUtils.hasText(jobTitle)) {
            missingFields.add("jobTitle");
        }
        if (!StringUtils.hasText(workEmail)) {
            missingFields.add("workEmail");
        }
        if (joinedOn == null) {
            missingFields.add("joinedOn");
        }
        return missingFields;
    }

    /** 비어 있는 명부 칸만 채운다. 이미 값이 있는 칸은 새 값이 와도 바꾸지 않는다. */
    public void fillMissingProfile(String phoneNumber, LocalDate birthDate, Gender gender, String department,
            String jobTitle, String workEmail, LocalDate joinedOn) {
        if (!StringUtils.hasText(this.phoneNumber)) {
            this.phoneNumber = phoneNumber;
        }
        if (this.birthDate == null) {
            this.birthDate = birthDate;
        }
        if (this.gender == null) {
            this.gender = gender;
        }
        if (!StringUtils.hasText(this.department)) {
            this.department = department;
        }
        if (!StringUtils.hasText(this.jobTitle)) {
            this.jobTitle = jobTitle;
        }
        if (!StringUtils.hasText(this.workEmail)) {
            this.workEmail = workEmail;
        }
        if (this.joinedOn == null) {
            this.joinedOn = joinedOn;
        }
    }

    /** 인사 담당자가 기업 명부에 새 임직원을 등록한다. */
    public static Employee register(Company company, String employeeNo, String name, String phoneNumber,
            String workEmail, LocalDate birthDate, Gender gender, String department, String jobTitle,
            LocalDate joinedOn) {
        Employee employee = new Employee(company, employeeNo, name);
        employee.updateProfile(phoneNumber, workEmail, birthDate, gender, department, jobTitle, joinedOn);
        return employee;
    }

    /** 인사 담당자가 명부 정보를 수정한다. */
    public void updateProfile(String employeeNo, String name, String phoneNumber, String workEmail,
            LocalDate birthDate, Gender gender, String department, String jobTitle, LocalDate joinedOn) {
        this.employeeNo = employeeNo;
        this.name = name;
        updateProfile(phoneNumber, workEmail, birthDate, gender, department, jobTitle, joinedOn);
    }

    private void updateProfile(String phoneNumber, String workEmail, LocalDate birthDate, Gender gender,
            String department, String jobTitle, LocalDate joinedOn) {
        this.phoneNumber = phoneNumber;
        this.workEmail = workEmail;
        this.birthDate = birthDate;
        this.gender = gender;
        this.department = department;
        this.jobTitle = jobTitle;
        this.joinedOn = joinedOn;
    }

    // 가입 전에 기업과 최초 담당자의 필수 명부 정보를 저장한다.
    public Employee(Company company, String employeeNo, String name) {
        this.company = company;
        this.employeeNo = employeeNo;
        this.name = name;
    }
}
