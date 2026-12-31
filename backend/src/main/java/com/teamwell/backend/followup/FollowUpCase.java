package com.teamwell.backend.followup;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.employee.Employee;
import com.teamwell.backend.examsubmission.ExamAssignment;
import com.teamwell.backend.examsubmission.ExamSubmission;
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
 * 사후관리 건 한 개(follow_up_cases). 검진 건마다 취소되지 않은 건은 하나만 있을 수 있다.
 * 만들기(지정), 안내 첫 발송 성공 때의 "관리 중" 전환, 관리 완료, 지정 취소를 한다. 완료·취소 뒤 되돌리기는 1차에 없다.
 */
@Entity
@Table(name = "follow_up_cases")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowUpCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_assignment_id", nullable = false)
    private ExamAssignment examAssignment;

    // 지정 근거가 된 결과지
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_submission_id", nullable = false)
    private ExamSubmission examSubmission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "designated_by_account_id", nullable = false)
    private Account designatedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_account_id")
    private Account assignedTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FollowUpStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "closure_reason")
    private ClosureReason closureReason;

    @Column(name = "closure_note", columnDefinition = "text")
    private String closureNote;

    @Column(name = "designation_reason", columnDefinition = "text")
    private String designationReason;

    // 서버가 UTC로 채운다. DB 기본값에 맡기지 않아야 저장 직후 응답에 같은 시각을 쓸 수 있다.
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "canceled_by_account_id")
    private Account canceledBy;

    @Column(name = "canceled_at")
    private LocalDateTime canceledAt;

    private FollowUpCase(ExamAssignment examAssignment, ExamSubmission examSubmission, Employee employee,
            Account designatedBy, Account assignedTo, String designationReason) {
        this.examAssignment = examAssignment;
        this.examSubmission = examSubmission;
        this.employee = employee;
        this.designatedBy = designatedBy;
        this.assignedTo = assignedTo;
        this.designationReason = designationReason;
        this.status = FollowUpStatus.PENDING;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** 안내를 처음 보내는 데 성공했을 때 "안내 전"에서 "관리 중"으로 바꾼다(API-HEALTH-015). */
    public void startManagement() {
        if (status != FollowUpStatus.PENDING) {
            throw new IllegalStateException("안내 전 상태에서만 관리 중으로 바꿀 수 있습니다.");
        }
        this.status = FollowUpStatus.IN_PROGRESS;
    }

    /** 관리 중인 건을 확인 완료로 닫는다(API-HEALTH-010). 퇴사 종료(RESIGNED)는 퇴사 처리가 따로 만든다. */
    public void complete(String note) {
        if (status != FollowUpStatus.IN_PROGRESS) {
            throw new IllegalStateException("관리 중인 건만 관리 완료로 바꿀 수 있습니다.");
        }
        this.status = FollowUpStatus.COMPLETED;
        this.closureReason = ClosureReason.CONFIRMED;
        this.closureNote = note;
        this.completedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** 퇴사한 직원의 안내 전 또는 진행 중 사후관리를 퇴사 사유로 종료한다. */
    public void closeForResignation(LocalDateTime now) {
        if (status != FollowUpStatus.PENDING && status != FollowUpStatus.IN_PROGRESS) {
            throw new IllegalStateException("안내 전 또는 진행 중인 사후관리만 퇴사 사유로 종료할 수 있습니다.");
        }
        this.status = FollowUpStatus.COMPLETED;
        this.closureReason = ClosureReason.RESIGNED;
        this.closureNote = null;
        this.completedAt = now;
    }

    /** 안내 전인 건의 지정을 취소한다. 건은 지우지 않고 취소한 사람과 시각을 남긴다(API-HEALTH-010). */
    public void cancel(Account canceledBy, String note) {
        if (status != FollowUpStatus.PENDING) {
            throw new IllegalStateException("안내 전인 건만 지정을 취소할 수 있습니다.");
        }
        this.status = FollowUpStatus.CANCELED;
        this.closureNote = note;
        this.canceledBy = canceledBy;
        this.canceledAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** 승인된 결과지를 근거로 "안내 전" 상태의 사후관리 건을 만든다. */
    public static FollowUpCase designate(ExamSubmission submission, Account designatedBy, Account assignedTo,
            String designationReason) {
        ExamAssignment assignment = submission.getExamAssignment();
        return new FollowUpCase(assignment, submission, assignment.getEmployee(), designatedBy, assignedTo,
                designationReason);
    }
}
