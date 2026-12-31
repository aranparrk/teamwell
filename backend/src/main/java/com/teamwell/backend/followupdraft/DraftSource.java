package com.teamwell.backend.followupdraft;

/** 안내문 초안을 누가 처음 만들었는지(follow_up_drafts.draft_source). */
public enum DraftSource {
    /** AI가 만든 초안. */
    AI,
    /** 보건 담당자가 기본 문장에서 시작해 직접 쓴 안내문. */
    MANUAL
}
