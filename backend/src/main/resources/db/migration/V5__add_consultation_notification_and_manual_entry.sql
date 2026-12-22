-- ============================================================
-- 1. 상담 일정 등록 알림
-- ============================================================

-- 기존 값 4개는 순서와 이름을 그대로 두고 맨 뒤에 상담 일정 알림을 추가한다.
ALTER TABLE notifications
    MODIFY COLUMN notification_type ENUM(
        'EXAM_SCHEDULE', 'EXAM_REMINDER', 'EXAM_REJECTED', 'FOLLOW_UP_GUIDANCE',
        'CONSULTATION_SCHEDULE'
    ) NOT NULL;

-- 상담은 사후관리 건에 속하므로 상담 일정 알림도 follow_up_case_id를 가진다.
-- 기존 검사는 FOLLOW_UP_GUIDANCE만 사후관리 건에 연결하게 막고 있어 새 종류를 함께 허용한다.
-- 기존 행은 모두 이전 조건을 만족하므로 새 조건에서도 통과한다.
ALTER TABLE notifications
    DROP CHECK chk_notifications_source,
    ADD CONSTRAINT chk_notifications_source CHECK (
        (notification_type IN ('FOLLOW_UP_GUIDANCE', 'CONSULTATION_SCHEDULE')
            AND follow_up_case_id IS NOT NULL AND exam_assignment_id IS NULL)
            OR
        (notification_type NOT IN ('FOLLOW_UP_GUIDANCE', 'CONSULTATION_SCHEDULE')
            AND exam_assignment_id IS NOT NULL AND follow_up_case_id IS NULL)
        );


-- ============================================================
-- 2. 상담 완료 메모
-- ============================================================

-- 상담 완료 때 보건 담당자가 남기는 메모. 비어 있을 수 있어 기존 행은 NULL로 남는다.
ALTER TABLE follow_up_consultations
    ADD COLUMN completion_note VARCHAR(500) NULL AFTER completed_at;


-- ============================================================
-- 3. 검진일·판정 직접 입력 표시
-- ============================================================

-- 보건 담당자가 검진일·판정을 직접 입력한 검수인지 표시한다. 기존 이력은 직접 입력이 아니므로 FALSE.
ALTER TABLE exam_submission_reviews
    ADD COLUMN exam_info_manually_entered BOOLEAN NOT NULL DEFAULT FALSE AFTER reason;
