-- ============================================================
-- 개발용 가짜 데이터(local 프로필 전용)
-- application-local.properties가 이 폴더를 Flyway 위치에 넣을 때만 실행된다.
-- 배포 서버(프로필 없음)에서는 실행되지 않는다.
--
-- R__ 파일은 내용이 바뀔 때마다 다시 실행된다. 그래서 모든 INSERT는 이미 있으면 건너뛴다.
-- INSERT IGNORE는 CHECK 위반 같은 진짜 오류도 경고로 숨기므로 쓰지 않는다(COM-07).
-- ON DUPLICATE KEY UPDATE id = id는 "같은 키가 이미 있음"만 넘어가고 다른 오류는 그대로 실패한다.
--
-- 모든 값은 명백한 가짜다(COM-08). 이메일은 예약 도메인 .test를 쓴다.
-- 모든 계정 비밀번호: teamwell-local-pass (Argon2id 해시, SecurityConfig와 같은 설정으로 만듦)
-- ============================================================

-- 1. 기업
INSERT INTO companies (name, business_registration_no, company_code)
VALUES ('테스트기업(가짜)', '0000000001', 'TW-0000-TEST')
ON DUPLICATE KEY UPDATE id = id;

SET @seed_company_id = (SELECT id FROM companies WHERE business_registration_no = '0000000001');

-- 2. 임직원 명부(필수 9개 칸 전부)
-- TEST-0005는 회원가입을 해 볼 수 있게 계정(3번)과 검진 대상(4번)을 만들지 않는다.
INSERT INTO employees (company_id, employee_no, name, phone_number, work_email, birth_date, gender,
                       department, job_title, joined_on)
VALUES (@seed_company_id, 'TEST-0001', '테스트인사', '01000000001', 'hr@teamwell.test', '1990-01-01', 'FEMALE',
        '인사팀', '매니저', '2020-01-01'),
       (@seed_company_id, 'TEST-0002', '테스트보건', '01000000002', 'health@teamwell.test', '1990-01-02', 'MALE',
        '보건팀', '보건관리자', '2020-01-02'),
       (@seed_company_id, 'TEST-0003', '테스트직원일', '01000000003', 'employee1@teamwell.test', '1995-01-03',
        'FEMALE', '개발팀', '사원', '2023-01-03'),
       (@seed_company_id, 'TEST-0004', '테스트직원이', '01000000004', 'employee2@teamwell.test', '1995-01-04',
        'MALE', '영업팀', '사원', '2023-01-04'),
       (@seed_company_id, 'TEST-0005', '테스트직원삼', '01000000005', 'employee3@teamwell.test', '1995-01-05',
        'FEMALE', '개발팀', '사원', '2023-01-05')
ON DUPLICATE KEY UPDATE id = id;

-- 3. 로그인 계정(운영자 1, 인사 담당자 1, 보건 담당자 1, 임직원 2)
SET @seed_password_hash = '{argon2}$argon2id$v=19$m=19456,t=2,p=1$qGg9jFI1WUeulX8bXf7+3w$UuX6qKrqqpXxonp/NsF9UkSYKNkgDWFeehR7oNF2nTg';

INSERT INTO accounts (employee_id, email, email_verified_at, password_hash, role)
VALUES (NULL, 'operator@teamwell.test', NOW(), @seed_password_hash, 'OPERATOR')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO accounts (employee_id, email, email_verified_at, password_hash, role)
SELECT e.id, e.work_email, NOW(), @seed_password_hash,
       CASE e.employee_no
           WHEN 'TEST-0001' THEN 'COMPANY_ADMIN'
           WHEN 'TEST-0002' THEN 'HEALTH_MANAGER'
           ELSE 'EMPLOYEE'
       END
FROM employees AS e
WHERE e.company_id = @seed_company_id
  AND e.employee_no IN ('TEST-0001', 'TEST-0002', 'TEST-0003', 'TEST-0004')
  AND e.ended_at IS NULL
ON DUPLICATE KEY UPDATE id = accounts.id;

-- 4. 올해 정기검진 대상 지정(TEST-0005를 뺀 4명, 마감일은 올해 마지막 날)
INSERT INTO exam_assignments (employee_id, exam_year, exam_type, round_no, due_on)
SELECT e.id, YEAR(CURDATE()), 'REGULAR', 1, MAKEDATE(YEAR(CURDATE()), 1) + INTERVAL 1 YEAR - INTERVAL 1 DAY
FROM employees AS e
WHERE e.company_id = @seed_company_id
  AND e.employee_no IN ('TEST-0001', 'TEST-0002', 'TEST-0003', 'TEST-0004')
  AND e.ended_at IS NULL
ON DUPLICATE KEY UPDATE id = exam_assignments.id;
