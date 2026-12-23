package com.teamwell.backend.accesslog;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 건강정보 열람 이력 한 줄(health_data_access_logs). "누가, 언제, 누구의 건을, 무엇으로 봤는지"를 남긴다.
 * 원본 데이터와 따로 보존할 수 있도록 열람 당시의 식별값을 그대로 적고, 외래키로 묶지 않는다.
 */
@Entity
@Table(name = "health_data_access_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HealthDataAccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    // 열람한 계정
    @Column(name = "actor_account_id", nullable = false)
    private Long actorAccountId;

    // 기록의 대상 직원
    @Column(name = "subject_employee_id", nullable = false)
    private Long subjectEmployeeId;

    @Column(name = "exam_submission_id", nullable = false)
    private Long examSubmissionId;

    // IPv4는 4바이트, IPv6는 16바이트
    @Column(name = "source_ip", nullable = false, length = 16)
    private byte[] sourceIp;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_type", nullable = false)
    private AccessType accessType;

    @Column(name = "accessed_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime accessedAt;

    public HealthDataAccessLog(Long companyId, Long actorAccountId, Long subjectEmployeeId,
            Long examSubmissionId, byte[] sourceIp, AccessType accessType) {
        this.companyId = companyId;
        this.actorAccountId = actorAccountId;
        this.subjectEmployeeId = subjectEmployeeId;
        this.examSubmissionId = examSubmissionId;
        this.sourceIp = sourceIp;
        this.accessType = accessType;
    }
}
