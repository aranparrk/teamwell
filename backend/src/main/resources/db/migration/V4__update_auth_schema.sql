-- 1. 임직원 명부 성별 추가
ALTER TABLE employees
    ADD COLUMN gender VARCHAR(20) NULL
    AFTER birth_date;

-- 2. 계정 이메일 인증 완료 시각 추가
ALTER TABLE accounts
    ADD COLUMN email_verified_at DATETIME NULL
    AFTER email;

-- 3. 계정 기반 인증 및 비밀번호 재설정 지원
ALTER TABLE auth_verifications
    MODIFY COLUMN employee_id BIGINT NULL,

    ADD COLUMN account_id BIGINT NULL
    AFTER employee_id,

    MODIFY COLUMN purpose ENUM(
    'SIGNUP_SMS',
    'SIGNUP_EMAIL',
    'SET_PASSWORD_EMAIL',
    'PASSWORD_RESET_EMAIL'
    ) NOT NULL,

    ADD COLUMN last_sent_at DATETIME NULL,

    ADD COLUMN revoked_at DATETIME NULL,

    ADD CONSTRAINT fk_auth_verifications_account
    FOREIGN KEY (account_id)
    REFERENCES accounts (id),

    ADD INDEX ix_auth_verifications_account
    (account_id, purpose, created_at),

    ADD CONSTRAINT chk_auth_verifications_target
    CHECK (
    (
    purpose IN (
    'SIGNUP_SMS',
    'SIGNUP_EMAIL',
    'SET_PASSWORD_EMAIL'
    )
    AND employee_id IS NOT NULL
    AND account_id IS NULL
    )
    OR
    (
    purpose = 'PASSWORD_RESET_EMAIL'
    AND account_id IS NOT NULL
    AND employee_id IS NULL
    )
    );