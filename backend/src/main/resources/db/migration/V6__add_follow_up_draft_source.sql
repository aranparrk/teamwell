-- 안내문을 AI가 만들었는지 보건 담당자가 직접 썼는지 구분한다. 기존 행은 모두 AI 초안이다.
ALTER TABLE follow_up_drafts
    ADD COLUMN draft_source ENUM('AI', 'MANUAL') NOT NULL DEFAULT 'AI' AFTER follow_up_case_id;
