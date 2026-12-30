package com.teamwell.backend.employee;

import java.time.LocalDateTime;

import com.teamwell.backend.account.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 퇴사한 임직원의 기업 소속 이력. */
@Entity
@Table(name = "employee_affiliation_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmployeeAffiliationHistory {

    @Id
    @Column(name = "employee_id")
    private Long employeeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    private EmployeeAffiliationHistory(Long employeeId, Account account, LocalDateTime endedAt) {
        this.employeeId = employeeId;
        this.account = account;
        this.endedAt = endedAt;
    }

    public static EmployeeAffiliationHistory record(Long employeeId, Account account, LocalDateTime endedAt) {
        return new EmployeeAffiliationHistory(employeeId, account, endedAt);
    }
}
