-- ============================================================
-- 1. 기업 · 임직원 명부 · 계정
-- ============================================================

-- 서비스 운영자가 등록하는 기업
CREATE TABLE companies (
                           id BIGINT AUTO_INCREMENT PRIMARY KEY,
                           name VARCHAR(200) NOT NULL,
                           business_registration_no CHAR(10) NOT NULL,
                           company_code VARCHAR(32) NULL, -- 임직원 가입에 사용하는 기업코드
                           created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

                           UNIQUE KEY uq_companies_business_no (business_registration_no),
                           UNIQUE KEY uq_companies_code (company_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 기업 담당자가 관리하는 임직원 명부
CREATE TABLE employees (
                           id BIGINT AUTO_INCREMENT PRIMARY KEY,
                           company_id BIGINT NOT NULL,
                           employee_no VARCHAR(50) NOT NULL,
                           name VARCHAR(100) NOT NULL,
                           phone_number VARCHAR(20) NULL, -- 일반 임직원 가입 시 SMS 인증에 사용하는 번호
                           work_email VARCHAR(254) NULL,
                           birth_date DATE NULL,
                           department VARCHAR(100) NULL,
                           job_title VARCHAR(100) NULL,
                           joined_on DATE NULL,
                           ended_at DATETIME NULL, -- 퇴사 또는 소속 해제 시각
                           created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

                           UNIQUE KEY uq_employees_company_no (company_id, employee_no),
                           CONSTRAINT fk_employees_company
                               FOREIGN KEY (company_id) REFERENCES companies (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 운영자, 기업 담당자, 보건 담당자, 임직원의 로그인 계정
CREATE TABLE accounts (
                          id BIGINT AUTO_INCREMENT PRIMARY KEY,
                          employee_id BIGINT NULL, -- 운영자는 NULL, 기업 사용자는 명부 한 행과 연결
                          email VARCHAR(254) COLLATE utf8mb4_bin NOT NULL,
                          password_hash VARCHAR(255) NULL,
                          google_subject VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NULL,
                          role ENUM('OPERATOR', 'COMPANY_ADMIN', 'HEALTH_MANAGER', 'EMPLOYEE') NOT NULL,
                          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          disabled_at DATETIME NULL,

                          UNIQUE KEY uq_accounts_employee (employee_id),
                          UNIQUE KEY uq_accounts_email (email),
                          UNIQUE KEY uq_accounts_google_subject (google_subject),
                          CONSTRAINT fk_accounts_employee
                              FOREIGN KEY (employee_id) REFERENCES employees (id),

    -- 이메일은 앞뒤 공백을 제거하고 소문자로 저장한다.
                          CONSTRAINT chk_accounts_email_normalized CHECK (
                              CAST(email AS BINARY) = CAST(LOWER(TRIM(email)) AS BINARY)
                              ),
                          CONSTRAINT chk_accounts_affiliation CHECK (
                              (role = 'OPERATOR' AND employee_id IS NULL)
                                  OR (role <> 'OPERATOR' AND employee_id IS NOT NULL)
                              ),
                          CONSTRAINT chk_accounts_credentials CHECK (
                              password_hash IS NOT NULL
                                  OR (role = 'EMPLOYEE' AND google_subject IS NOT NULL)
                              )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


-- ============================================================
-- 2. 최초 담당자 초대 · 인증 · 약관 · 세션
-- ============================================================

-- 서비스 운영자가 최초 기업 담당자에게 발급한 이메일 초대
CREATE TABLE company_invitations (
                                     id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                     employee_id BIGINT NOT NULL,
                                     invited_by_account_id BIGINT NOT NULL,
                                     email VARCHAR(254) NOT NULL,
                                     token_hash BINARY(32) NOT NULL,
                                     delivery_status ENUM('PENDING', 'SENT', 'FAILED') NOT NULL DEFAULT 'PENDING',
                                     created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                     sent_at DATETIME NULL,
                                     expires_at DATETIME NOT NULL,
                                     used_at DATETIME NULL,
                                     revoked_at DATETIME NULL,

                                     UNIQUE KEY uq_company_invitations_token (token_hash),
                                     KEY ix_company_invitations_employee (employee_id, created_at),
                                     CONSTRAINT fk_company_invitations_employee
                                         FOREIGN KEY (employee_id) REFERENCES employees (id),
                                     CONSTRAINT fk_company_invitations_inviter
                                         FOREIGN KEY (invited_by_account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 가입용 SMS·이메일 인증과 비밀번호 설정용 이메일 인증
CREATE TABLE auth_verifications (
                                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                    employee_id BIGINT NOT NULL,
                                    purpose ENUM('SIGNUP_SMS', 'SIGNUP_EMAIL', 'SET_PASSWORD_EMAIL') NOT NULL,
                                    destination VARCHAR(254) NOT NULL, -- 인증번호나 링크를 발송한 연락처
                                    token_hash BINARY(32) NOT NULL,
                                    otp_hmac BINARY(32) NULL, -- SMS 인증번호 검증에 사용하는 값
                                    failed_attempts INT UNSIGNED NOT NULL DEFAULT 0,
                                    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    expires_at DATETIME NOT NULL,
                                    verified_at DATETIME NULL,
                                    used_at DATETIME NULL,

                                    UNIQUE KEY uq_auth_verifications_token (token_hash),
                                    KEY ix_auth_verifications_employee (employee_id, purpose, created_at),
                                    CONSTRAINT fk_auth_verifications_employee
                                        FOREIGN KEY (employee_id) REFERENCES employees (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 계정별 약관 버전과 동의 시각
CREATE TABLE account_term_consents (
                                       account_id BIGINT NOT NULL,
                                       term_code VARCHAR(50) NOT NULL,
                                       term_version VARCHAR(30) NOT NULL,
                                       agreed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                       PRIMARY KEY (account_id, term_code, term_version),
                                       CONSTRAINT fk_account_term_consents_account
                                           FOREIGN KEY (account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 로그인 세션과 만료·폐기 시각
CREATE TABLE auth_sessions (
                               id BIGINT AUTO_INCREMENT PRIMARY KEY,
                               account_id BIGINT NOT NULL,
                               token_hash BINARY(32) NOT NULL,
                               created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               expires_at DATETIME NOT NULL,
                               revoked_at DATETIME NULL,

                               UNIQUE KEY uq_auth_sessions_token (token_hash),
                               KEY ix_auth_sessions_account (account_id, revoked_at),
                               CONSTRAINT fk_auth_sessions_account
                                   FOREIGN KEY (account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


-- ============================================================
-- 3. 검진 대상 · 결과지 · 공식 판정 · 검사 항목 · 검수
-- ============================================================

-- 추가검진이 참조하는 follow_up_cases는 아래에서 생성한다.
-- exam_assignments를 만드는 동안만 현재 연결의 외래키 검사를 잠시 해제한다.
SET @teamwell_previous_fk_checks = @@SESSION.foreign_key_checks;
SET SESSION foreign_key_checks = 0;

CREATE TABLE exam_assignments (
                                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                  employee_id BIGINT NOT NULL,
                                  exam_year SMALLINT UNSIGNED NOT NULL,
                                  exam_type ENUM('REGULAR', 'ADDITIONAL') NOT NULL,
                                  round_no SMALLINT UNSIGNED NOT NULL DEFAULT 1,
                                  source_follow_up_case_id BIGINT NULL, -- 추가검진을 요청한 사후관리 건
                                  scheduled_on DATE NULL,
                                  due_on DATE NULL,
                                  completed_at DATETIME NULL,
                                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- 정기검진은 직원당 연 1건, 추가검진은 차수별로 관리한다.
                                  UNIQUE KEY uq_exam_assignments_round (
                                      employee_id, exam_year, exam_type, round_no
                                      ),
                                  UNIQUE KEY uq_exam_assignments_employee_id (employee_id, id),
                                  CONSTRAINT fk_exam_assignments_employee
                                      FOREIGN KEY (employee_id) REFERENCES employees (id),
                                  CONSTRAINT fk_exam_assignments_source_case
                                      FOREIGN KEY (employee_id, source_follow_up_case_id)
                                          REFERENCES follow_up_cases (employee_id, id),
                                  CONSTRAINT chk_exam_assignments_round CHECK (
                                      (exam_type = 'REGULAR' AND round_no = 1)
                                          OR (exam_type = 'ADDITIONAL' AND round_no >= 1)
                                      ),
                                  CONSTRAINT chk_exam_assignments_source_case CHECK (
                                      exam_type = 'ADDITIONAL' OR source_follow_up_case_id IS NULL
                                      )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

SET SESSION foreign_key_checks = @teamwell_previous_fk_checks;

-- PDF 제출 한 건. 재제출은 같은 검진 대상에 새 행으로 기록한다.
CREATE TABLE exam_submissions (
                                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                  exam_assignment_id BIGINT NOT NULL,
                                  submitted_by_account_id BIGINT NOT NULL,
                                  pdf_storage_key VARCHAR(512) NOT NULL,
                                  original_filename VARCHAR(255) NOT NULL,
                                  file_size_bytes INT UNSIGNED NOT NULL,
                                  examined_on DATE NULL,
                                  extraction_status ENUM('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED')
        NOT NULL DEFAULT 'PENDING',
                                  extraction_error_code VARCHAR(50) NULL,
                                  overall_finding TEXT NULL, -- 검진기관의 종합 소견 원문
                                  consent_policy_version VARCHAR(30) NULL,
                                  consented_at DATETIME NULL,
                                  submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  extracted_at DATETIME NULL,

                                  UNIQUE KEY uq_exam_submissions_assignment_id (exam_assignment_id, id),
                                  KEY ix_exam_submissions_assignment (exam_assignment_id, submitted_at),
                                  CONSTRAINT fk_exam_submissions_assignment
                                      FOREIGN KEY (exam_assignment_id) REFERENCES exam_assignments (id),
                                  CONSTRAINT fk_exam_submissions_submitter
                                      FOREIGN KEY (submitted_by_account_id) REFERENCES accounts (id),
                                  CONSTRAINT chk_exam_submissions_file_size CHECK (
                                      file_size_bytes BETWEEN 1 AND 10485760
                                      ),
                                  CONSTRAINT chk_exam_submissions_consent CHECK (
                                      (consent_policy_version IS NULL AND consented_at IS NULL)
                                          OR (consent_policy_version IS NOT NULL AND consented_at IS NOT NULL)
                                      )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 검진기관의 공식 판정. 결과지 한 장에 여러 판정을 저장할 수 있다.
CREATE TABLE exam_submission_judgments (
                                           id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                           exam_submission_id BIGINT NOT NULL,
                                           judgment_code ENUM(
        'NORMAL_A',
        'NORMAL_B',
        'GENERAL_DISEASE_SUSPECTED',
        'HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED',
        'UNDER_TREATMENT'
    ) NOT NULL,

                                           UNIQUE KEY uq_exam_submission_judgments (exam_submission_id, judgment_code),
                                           KEY ix_exam_submission_judgments_code (judgment_code, exam_submission_id),
                                           CONSTRAINT fk_exam_submission_judgments_submission
                                               FOREIGN KEY (exam_submission_id) REFERENCES exam_submissions (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 결과지에서 추출한 검사 항목별 수치·단위·참고치
CREATE TABLE exam_result_items (
                                   id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                   exam_submission_id BIGINT NOT NULL,
                                   item_code VARCHAR(64) NOT NULL,
                                   item_name VARCHAR(100) NOT NULL,
                                   numeric_value DECIMAL(14, 4) NULL,
                                   text_value VARCHAR(500) NULL,
                                   unit VARCHAR(30) NULL,
                                   reference_range VARCHAR(100) NULL,

                                   UNIQUE KEY uq_exam_result_items_code (exam_submission_id, item_code),
                                   CONSTRAINT fk_exam_result_items_submission
                                       FOREIGN KEY (exam_submission_id) REFERENCES exam_submissions (id),
                                   CONSTRAINT chk_exam_result_items_value CHECK (
                                       numeric_value IS NOT NULL OR text_value IS NOT NULL
                                       )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 결과지 승인·반려·승인 취소 이력
CREATE TABLE exam_submission_reviews (
                                         id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                         exam_submission_id BIGINT NOT NULL,
                                         reviewer_account_id BIGINT NOT NULL,
                                         action ENUM('APPROVED', 'REJECTED', 'APPROVAL_REVOKED') NOT NULL,
                                         reason TEXT NULL,
                                         reviewed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                         KEY ix_exam_submission_reviews_history (exam_submission_id, id),
                                         CONSTRAINT fk_exam_submission_reviews_submission
                                             FOREIGN KEY (exam_submission_id) REFERENCES exam_submissions (id),
                                         CONSTRAINT fk_exam_submission_reviews_reviewer
                                             FOREIGN KEY (reviewer_account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


-- ============================================================
-- 4. 사후관리 · AI 안내 초안 · 알림
-- ============================================================

-- 검진 대상 한 건에 사후관리 한 건을 두고, 지정 근거가 된 제출본을 연결한다.
CREATE TABLE follow_up_cases (
                                 id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                 exam_assignment_id BIGINT NOT NULL,
                                 exam_submission_id BIGINT NOT NULL,
                                 employee_id BIGINT NOT NULL,
                                 designated_by_account_id BIGINT NOT NULL,
                                 assigned_to_account_id BIGINT NULL,
                                 status ENUM('PENDING', 'IN_PROGRESS', 'COMPLETED') NOT NULL DEFAULT 'PENDING',
                                 designation_reason TEXT NULL,
                                 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 completed_at DATETIME NULL,

                                 UNIQUE KEY uq_follow_up_cases_assignment (exam_assignment_id),
                                 UNIQUE KEY uq_follow_up_cases_employee_id (employee_id, id),
                                 KEY ix_follow_up_cases_assignee (assigned_to_account_id, status),

    -- 직원, 검진 대상, 결과지가 서로 일치하는지 검증한다.
                                 CONSTRAINT fk_follow_up_cases_assignment_employee
                                     FOREIGN KEY (employee_id, exam_assignment_id)
                                         REFERENCES exam_assignments (employee_id, id),
                                 CONSTRAINT fk_follow_up_cases_submission_assignment
                                     FOREIGN KEY (exam_assignment_id, exam_submission_id)
                                         REFERENCES exam_submissions (exam_assignment_id, id),
                                 CONSTRAINT fk_follow_up_cases_designator
                                     FOREIGN KEY (designated_by_account_id) REFERENCES accounts (id),
                                 CONSTRAINT fk_follow_up_cases_assignee
                                     FOREIGN KEY (assigned_to_account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- AI 원본, 보건 담당자 수정본, 참고 근거
CREATE TABLE follow_up_drafts (
                                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                  follow_up_case_id BIGINT NOT NULL,
                                  ai_summary TEXT NULL,
                                  generated_body TEXT NOT NULL,
                                  edited_body TEXT NULL,
                                  source_references JSON NULL,
                                  reviewed_by_account_id BIGINT NULL,
                                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  reviewed_at DATETIME NULL,

                                  UNIQUE KEY uq_follow_up_drafts_case_id (follow_up_case_id, id),
                                  KEY ix_follow_up_drafts_case (follow_up_case_id, created_at),
                                  CONSTRAINT fk_follow_up_drafts_case
                                      FOREIGN KEY (follow_up_case_id) REFERENCES follow_up_cases (id),
                                  CONSTRAINT fk_follow_up_drafts_reviewer
                                      FOREIGN KEY (reviewed_by_account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 임직원에게 전달하는 최종 안내 본문과 사용한 AI 초안
CREATE TABLE notifications (
                               id BIGINT AUTO_INCREMENT PRIMARY KEY,
                               exam_assignment_id BIGINT NULL,
                               follow_up_case_id BIGINT NULL,
                               follow_up_draft_id BIGINT NULL, -- AI 초안을 사용한 사후관리 안내에 연결
                               created_by_account_id BIGINT NULL, -- 자동 생성 알림은 NULL 가능
                               notification_type ENUM(
        'EXAM_SCHEDULE', 'EXAM_REMINDER', 'EXAM_REJECTED', 'FOLLOW_UP_GUIDANCE'
    ) NOT NULL,
                               title VARCHAR(200) NOT NULL,
                               body TEXT NOT NULL,
                               scheduled_at DATETIME NULL,
                               created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               read_at DATETIME NULL,

                               KEY ix_notifications_exam (exam_assignment_id, created_at),
                               KEY ix_notifications_follow_up (follow_up_case_id, created_at),
                               CONSTRAINT fk_notifications_exam
                                   FOREIGN KEY (exam_assignment_id) REFERENCES exam_assignments (id),
                               CONSTRAINT fk_notifications_case
                                   FOREIGN KEY (follow_up_case_id) REFERENCES follow_up_cases (id),

    -- 안내와 초안이 같은 사후관리 건에 속해야 한다.
                               CONSTRAINT fk_notifications_follow_up_draft
                                   FOREIGN KEY (follow_up_case_id, follow_up_draft_id)
                                       REFERENCES follow_up_drafts (follow_up_case_id, id),
                               CONSTRAINT fk_notifications_creator
                                   FOREIGN KEY (created_by_account_id) REFERENCES accounts (id),
                               CONSTRAINT chk_notifications_source CHECK (
                                   (notification_type = 'FOLLOW_UP_GUIDANCE'
                                       AND follow_up_case_id IS NOT NULL AND exam_assignment_id IS NULL)
                                       OR
                                   (notification_type <> 'FOLLOW_UP_GUIDANCE'
                                       AND exam_assignment_id IS NOT NULL AND follow_up_case_id IS NULL)
                                   ),
                               CONSTRAINT chk_notifications_follow_up_draft CHECK (
                                   follow_up_draft_id IS NULL OR follow_up_case_id IS NOT NULL
                                   )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 알림 발송 시도별 결과. 실제 발송 여부는 SENT 이력으로 판단한다.
CREATE TABLE notification_deliveries (
                                         id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                         notification_id BIGINT NOT NULL,
                                         delivery_status ENUM('SENT', 'FAILED') NOT NULL,
                                         failure_reason VARCHAR(500) NULL,
                                         attempted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                         KEY ix_notification_deliveries_history (notification_id, attempted_at),
                                         CONSTRAINT fk_notification_deliveries_notification
                                             FOREIGN KEY (notification_id) REFERENCES notifications (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


-- ============================================================
-- 5. 건강정보 열람 이력
-- ============================================================

-- 원본 데이터와 독립적으로 보존할 수 있도록 열람 당시 식별값을 기록한다.
CREATE TABLE health_data_access_logs (
                                         id BIGINT AUTO_INCREMENT PRIMARY KEY,
                                         company_id BIGINT NOT NULL,
                                         actor_account_id BIGINT NOT NULL, -- 열람한 계정
                                         subject_employee_id BIGINT NOT NULL, -- 기록의 대상 직원
                                         exam_submission_id BIGINT NOT NULL,
                                         source_ip VARBINARY(16) NOT NULL,
                                         access_type ENUM('VIEW_RESULT', 'VIEW_PDF', 'DOWNLOAD_PDF') NOT NULL,
                                         accessed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

                                         KEY ix_health_data_access_logs_company (company_id, accessed_at),
                                         KEY ix_health_data_access_logs_actor (actor_account_id, accessed_at),
                                         KEY ix_health_data_access_logs_submission (exam_submission_id, accessed_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;