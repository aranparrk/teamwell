-- ============================================================
-- 1. 사후관리 종료 · 취소 기록
-- ============================================================

-- 완료 메모, 종료 사유(확인 완료·퇴사), 지정 취소 기록을 남긴다.
ALTER TABLE follow_up_cases
    MODIFY COLUMN status ENUM('PENDING', 'IN_PROGRESS', 'COMPLETED', 'CANCELED')
        NOT NULL DEFAULT 'PENDING',
    ADD COLUMN closure_reason ENUM('CONFIRMED', 'RESIGNED') NULL AFTER status,
    ADD COLUMN closure_note TEXT NULL AFTER closure_reason, -- 완료 또는 취소 때 보건 담당자가 남긴 확인 내용
    ADD COLUMN canceled_by_account_id BIGINT NULL AFTER completed_at,
    ADD COLUMN canceled_at DATETIME NULL AFTER canceled_by_account_id;

-- 기존 완료 건은 확인 완료로 보고 완료 시각이 비어 있으면 생성 시각으로 채운다.
UPDATE follow_up_cases
SET closure_reason = 'CONFIRMED',
    completed_at = COALESCE(completed_at, created_at)
WHERE status = 'COMPLETED';

ALTER TABLE follow_up_cases
    ADD CONSTRAINT fk_follow_up_cases_canceler
        FOREIGN KEY (canceled_by_account_id) REFERENCES accounts (id),
    ADD CONSTRAINT chk_follow_up_cases_completion CHECK (
        (status = 'COMPLETED' AND completed_at IS NOT NULL AND closure_reason IS NOT NULL)
            OR (status <> 'COMPLETED' AND completed_at IS NULL AND closure_reason IS NULL)
        ),
    ADD CONSTRAINT chk_follow_up_cases_cancellation CHECK (
        (status = 'CANCELED' AND canceled_at IS NOT NULL AND canceled_by_account_id IS NOT NULL)
            OR (status <> 'CANCELED' AND canceled_at IS NULL AND canceled_by_account_id IS NULL)
        );

-- 취소된 건은 남겨 두고, 같은 검진 건에 사후관리를 다시 지정할 수 있게 한다.
ALTER TABLE follow_up_cases
    ADD COLUMN active_exam_assignment_id BIGINT
        GENERATED ALWAYS AS (CASE WHEN status <> 'CANCELED' THEN exam_assignment_id END) STORED,
    ADD UNIQUE KEY uq_follow_up_cases_active_assignment (active_exam_assignment_id);

ALTER TABLE follow_up_cases
    DROP INDEX uq_follow_up_cases_assignment;


-- ============================================================
-- 2. 상담 일정 · 직원 체크리스트
-- ============================================================

-- 보건 담당자가 등록한 상담 일정과 상담 완료 기록
CREATE TABLE follow_up_consultations (
                                         id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                         follow_up_case_id BIGINT NOT NULL,
                                         scheduled_at DATETIME NOT NULL,
                                         location VARCHAR(200) NOT NULL,
                                         created_by_account_id BIGINT NOT NULL,
                                         completed_by_account_id BIGINT NULL,
                                         created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                         completed_at DATETIME NULL,
                                         canceled_at DATETIME NULL,

                                         KEY ix_follow_up_consultations_case (follow_up_case_id, scheduled_at),
                                         CONSTRAINT fk_follow_up_consultations_case
                                             FOREIGN KEY (follow_up_case_id) REFERENCES follow_up_cases (id),
                                         CONSTRAINT fk_follow_up_consultations_creator
                                             FOREIGN KEY (created_by_account_id) REFERENCES accounts (id),
                                         CONSTRAINT fk_follow_up_consultations_completer
                                             FOREIGN KEY (completed_by_account_id) REFERENCES accounts (id),
                                         CONSTRAINT chk_follow_up_consultations_completion CHECK (
                                             (completed_at IS NULL AND completed_by_account_id IS NULL)
                                                 OR (completed_at IS NOT NULL AND completed_by_account_id IS NOT NULL)
                                             ),
                                         CONSTRAINT chk_follow_up_consultations_final_state CHECK (
                                             completed_at IS NULL OR canceled_at IS NULL
                                             )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 안내와 함께 전달한 실천 항목과 임직원의 완료 체크
CREATE TABLE follow_up_checklist_items (
                                           id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                           follow_up_case_id BIGINT NOT NULL,
                                           sort_order SMALLINT UNSIGNED NOT NULL,
                                           item_text VARCHAR(200) NOT NULL,
                                           created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                           completed_at DATETIME NULL,

                                           UNIQUE KEY uq_follow_up_checklist_items_order (follow_up_case_id, sort_order),
                                           CONSTRAINT fk_follow_up_checklist_items_case
                                               FOREIGN KEY (follow_up_case_id) REFERENCES follow_up_cases (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


-- ============================================================
-- 3. 공휴일
-- ============================================================

-- 공휴일 API에서 받아 둔 날짜. 제출 기한 계산과 평일 알림 발송에 사용한다.
CREATE TABLE holidays (
                          holiday_on DATE PRIMARY KEY,
                          name VARCHAR(100) NOT NULL,
                          fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
