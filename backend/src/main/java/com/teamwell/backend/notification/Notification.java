package com.teamwell.backend.notification;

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
 * 임직원에게 가는 알림 한 건(notifications). 받는 사람은 연결된 검진 건 또는 사후관리 건의 직원이다.
 * 지금은 검진 건에 연결되는 결과지 반려 알림·추가검진 재안내와, 사후관리 건에 연결되는 사후관리 안내만 만든다.
 */
@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_assignment_id")
    private Long examAssignmentId;

    @Column(name = "follow_up_case_id")
    private Long followUpCaseId;

    // AI 초안을 사용한 사후관리 안내에 연결한다.
    @Column(name = "follow_up_draft_id")
    private Long followUpDraftId;

    @Column(name = "created_by_account_id")
    private Long createdByAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false)
    private NotificationType notificationType;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String body;

    private Notification(Long examAssignmentId, Long createdByAccountId, NotificationType notificationType,
            String title, String body) {
        this.examAssignmentId = examAssignmentId;
        this.createdByAccountId = createdByAccountId;
        this.notificationType = notificationType;
        this.title = title;
        this.body = body;
    }

    /** 사후관리 안내. 사후관리 건과 사용한 초안에 연결한다(DB 검사: 이 종류는 사후관리 건에만 연결). */
    public static Notification followUpGuidance(Long followUpCaseId, Long followUpDraftId, Long createdByAccountId,
            String title, String body) {
        Notification notification = new Notification(null, createdByAccountId, NotificationType.FOLLOW_UP_GUIDANCE,
                title, body);
        notification.followUpCaseId = followUpCaseId;
        notification.followUpDraftId = followUpDraftId;
        return notification;
    }

    /** 추가검진 미제출 재안내. 검진 건에 연결한다. 자동 알림은 만든 사람이 없다(createdByAccountId가 null). */
    public static Notification examReminder(Long examAssignmentId, Long createdByAccountId, String title,
            String body) {
        return new Notification(examAssignmentId, createdByAccountId, NotificationType.EXAM_REMINDER, title, body);
    }

    /** 상담 일정 알림. 사후관리 건에 연결한다(DB 검사: 이 종류는 사후관리 건에만 연결). */
    public static Notification consultationSchedule(Long followUpCaseId, Long createdByAccountId, String title,
            String body) {
        Notification notification = new Notification(null, createdByAccountId,
                NotificationType.CONSULTATION_SCHEDULE, title, body);
        notification.followUpCaseId = followUpCaseId;
        return notification;
    }

    /** 결과지 반려 알림. 검진 건에 연결한다(DB 검사: 이 종류는 검진 건에만 연결). */
    public static Notification examRejected(Long examAssignmentId, Long createdByAccountId, String title,
            String body) {
        return new Notification(examAssignmentId, createdByAccountId, NotificationType.EXAM_REJECTED, title, body);
    }

    /** 건강검진 독려 알림. 검진 상세나 결과는 본문에 넣지 않는다. */
    public static Notification examReminder(Long examAssignmentId, Long createdByAccountId, String message) {
        return new Notification(examAssignmentId, createdByAccountId, NotificationType.EXAM_REMINDER,
                "건강검진을 안내드립니다", message == null || message.isBlank()
                        ? "올해 건강검진 대상입니다. 검진 마감일 전까지 검진을 완료해 주세요." : message.strip());
    }
}
