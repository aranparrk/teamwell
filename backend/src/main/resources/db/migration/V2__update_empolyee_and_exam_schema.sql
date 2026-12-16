ALTER TABLE accounts
DROP CHECK chk_accounts_affiliation,
    DROP CHECK chk_accounts_credentials,
    ADD CONSTRAINT chk_accounts_current_employee CHECK (
        (role = 'OPERATOR' AND employee_id IS NULL)
        OR role = 'EMPLOYEE'
        OR (role IN ('COMPANY_ADMIN', 'HEALTH_MANAGER') AND employee_id IS NOT NULL)
    ),
    ADD CONSTRAINT chk_accounts_sign_in_method CHECK (
        password_hash IS NOT NULL OR google_subject IS NOT NULL
    );

-- 같은 회사에 같은 사번으로 재입사해도 이전 명부와 검진 이력을 보존한다.
ALTER TABLE employees
    ADD COLUMN active_employee_no VARCHAR(50)
        GENERATED ALWAYS AS (CASE WHEN ended_at IS NULL THEN employee_no END) STORED,
    ADD UNIQUE KEY uq_employees_company_active_no (company_id, active_employee_no);

ALTER TABLE employees
DROP INDEX uq_employees_company_no;

CREATE TABLE employee_affiliation_history (
                                              employee_id BIGINT PRIMARY KEY,
                                              account_id BIGINT NULL,
                                              ended_at DATETIME NOT NULL,
                                              CONSTRAINT fk_affiliation_history_employee
                                                  FOREIGN KEY (employee_id) REFERENCES employees (id),
                                              CONSTRAINT fk_affiliation_history_account
                                                  FOREIGN KEY (account_id) REFERENCES accounts (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 이미 퇴사 처리된 직원의 소속 이력을 보관하고 계정 연결을 해제한다.
START TRANSACTION;

INSERT INTO employee_affiliation_history (employee_id, account_id, ended_at)
SELECT e.id, a.id, e.ended_at
FROM employees AS e
         LEFT JOIN accounts AS a ON a.employee_id = e.id
WHERE e.ended_at IS NOT NULL;

UPDATE accounts AS a
    JOIN employee_affiliation_history AS h ON h.employee_id = a.employee_id
    SET a.employee_id = NULL, a.role = 'EMPLOYEE';

COMMIT;

ALTER TABLE exam_assignments
    ADD COLUMN reported_exam_on DATE NULL,
    ADD COLUMN attendance_status ENUM(
        'NOT_EXAMINED', 'PENDING_CONFIRMATION', 'COMPLETED', 'EXCLUDED'
    ) NOT NULL DEFAULT 'NOT_EXAMINED';

UPDATE exam_assignments
SET attendance_status = 'COMPLETED'
WHERE completed_at IS NOT NULL;

ALTER TABLE exam_assignments
    ADD CONSTRAINT chk_exam_assignments_reported_date CHECK (
        attendance_status <> 'PENDING_CONFIRMATION' OR reported_exam_on IS NOT NULL
        ),
    ADD CONSTRAINT chk_exam_assignments_completion CHECK (
        (attendance_status = 'COMPLETED' AND completed_at IS NOT NULL)
        OR (attendance_status <> 'COMPLETED' AND completed_at IS NULL)
    );