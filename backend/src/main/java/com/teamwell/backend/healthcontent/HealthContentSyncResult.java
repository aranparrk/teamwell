package com.teamwell.backend.healthcontent;

import java.util.List;

/** AI 서비스가 돌려주는 건강정보 동기화 결과. */
public record HealthContentSyncResult(int checked, int added, int deactivated, int unchanged,
        List<FailedContent> failed) {

    public record FailedContent(String contentId, String reason) {
    }
}
