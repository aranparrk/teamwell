package com.teamwell.backend.followupdraft;

import com.fasterxml.jackson.annotation.JsonIgnore;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 안내 초안 저장·검토 완료 요청(API-HEALTH-014). 두 칸 모두 "보내지 않음"과 "보냄"이 다른 뜻이다.
 * <p>
 * editedBody: 안 보내면 그대로, {@code null}을 보내면 수정본을 지우고 AI 원본을 쓴다.
 * 이 둘을 구분하려고 record 대신 setter가 있는 클래스로 받는다. JSON에 칸이 있을 때만 setter가
 * 불리므로({@code null}을 보내도 불린다) 보냈는지 여부를 {@link #isEditedBodyProvided()}로 알 수 있다.
 * (Jackson 3에서 {@code Optional}로 받으면 칸이 없을 때도 비어 있는 값이 들어와 둘을 구분할 수 없었다.)
 */
public class FollowUpDraftUpdateRequest {

    @Schema(description = "보건 담당자 수정본(최대 2,000자). 보내지 않으면 그대로, null이면 수정본을 지우고 AI 원본을 쓴다",
            example = "수정한 안내문", nullable = true)
    // null은 "수정본 지우기"라서 허용하고, 글을 보냈다면 공백만 있는 글은 막는다.
    @Pattern(regexp = ".*\\S.*", flags = Pattern.Flag.DOTALL, message = "안내문을 입력해 주세요.")
    @Size(max = 2000, message = "안내문은 2,000자 이내로 입력해 주세요.")
    private String editedBody;

    @Schema(description = "true면 검토 완료, false면 검토 완료 해제. 보내지 않으면 그대로", example = "true",
            nullable = true)
    private Boolean reviewCompleted;

    @JsonIgnore
    private boolean editedBodyProvided;

    public String getEditedBody() {
        return editedBody;
    }

    public void setEditedBody(String editedBody) {
        this.editedBody = editedBody;
        this.editedBodyProvided = true;
    }

    public Boolean getReviewCompleted() {
        return reviewCompleted;
    }

    public void setReviewCompleted(Boolean reviewCompleted) {
        this.reviewCompleted = reviewCompleted;
    }

    @JsonIgnore
    @Schema(hidden = true)
    public boolean isEditedBodyProvided() {
        return editedBodyProvided;
    }
}
