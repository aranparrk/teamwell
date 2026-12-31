package com.teamwell.backend.followupconsultation;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 상담 일정 한 건(follow_up_consultations). 예정 상태에서 완료 또는 취소 중 하나로만 끝난다. 시각은 모두 UTC다.
 */
@Entity
@Table(name = "follow_up_consultations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowUpConsultation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "follow_up_case_id", nullable = false)
    private Long followUpCaseId;

    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(nullable = false, length = 200)
    private String location;

    @Column(name = "created_by_account_id", nullable = false)
    private Long createdByAccountId;

    @Column(name = "completed_by_account_id")
    private Long completedByAccountId;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "completion_note", length = 500)
    private String completionNote;

    @Column(name = "canceled_at")
    private LocalDateTime canceledAt;

    public FollowUpConsultation(Long followUpCaseId, LocalDateTime scheduledAt, String location,
            Long createdByAccountId) {
        this.followUpCaseId = followUpCaseId;
        this.scheduledAt = scheduledAt;
        this.location = location;
        this.createdByAccountId = createdByAccountId;
    }

    /** 완료도 취소도 안 된 예정 상담인지. */
    public boolean isOpen() {
        return completedAt == null && canceledAt == null;
    }

    public void complete(Long accountId, String note) {
        requireOpen();
        this.completedByAccountId = accountId;
        this.completedAt = now();
        this.completionNote = note;
    }

    public void cancel() {
        requireOpen();
        this.canceledAt = now();
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw new IllegalStateException("예정 상태의 상담만 바꿀 수 있습니다.");
        }
    }

    // DB의 DATETIME은 초까지만 담으므로, 응답과 저장 값이 같도록 초 아래를 버린다.
    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }
}
