package com.teamwell.backend.followupdraft;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.teamwell.backend.account.Account;
import com.teamwell.backend.followup.FollowUpCase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 안내문 초안 한 개(follow_up_drafts). AI가 썼거나 기본 문장에서 직접 쓰기 시작한 것이다. 원본(generatedBody)은 바꾸지 않고,
 * 보건 담당자가 고친 글은 editedBody에 따로 저장한다. 검토 완료 여부는 reviewedAt이 있는지로 안다.
 */
@Entity
@Table(name = "follow_up_drafts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowUpDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "follow_up_case_id", nullable = false)
    private FollowUpCase followUpCase;

    @Enumerated(EnumType.STRING)
    @Column(name = "draft_source", nullable = false)
    private DraftSource source;

    @Column(name = "ai_summary", columnDefinition = "text")
    private String aiSummary;

    @Column(name = "generated_body", nullable = false, columnDefinition = "text")
    private String generatedBody;

    @Column(name = "edited_body", columnDefinition = "text")
    private String editedBody;

    // 참고 근거. 형식은 RAG 설계서가 정하므로 JSON 글자 그대로 보관한다.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_references")
    private String sourceReferences;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_account_id")
    private Account reviewedBy;

    // 서버가 UTC로 채운다. 저장 직후 응답에 같은 시각을 쓰기 위해 DB 기본값에 맡기지 않는다.
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    private FollowUpDraft(FollowUpCase followUpCase, DraftSource source, String aiSummary, String generatedBody,
            String sourceReferences) {
        this.followUpCase = followUpCase;
        this.source = source;
        this.aiSummary = aiSummary;
        this.generatedBody = generatedBody;
        this.sourceReferences = sourceReferences;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** AI가 만든 결과를 새 초안으로 만든다. */
    public static FollowUpDraft generated(FollowUpCase followUpCase, String aiSummary, String generatedBody,
            String sourceReferences) {
        return new FollowUpDraft(followUpCase, DraftSource.AI, aiSummary, generatedBody, sourceReferences);
    }

    /** 보건 담당자가 직접 쓰기 시작한 안내문. 요약과 참고 근거는 없고, 기본 문장이 원본이 된다. */
    public static FollowUpDraft manual(FollowUpCase followUpCase, String templateBody) {
        return new FollowUpDraft(followUpCase, DraftSource.MANUAL, null, templateBody, null);
    }

    /** 고친 글을 저장한다. null이면 수정본을 지워 AI 원본을 쓰게 한다. AI 원본은 건드리지 않는다. */
    public void changeEditedBody(String editedBody) {
        this.editedBody = editedBody;
    }

    /** 검토 완료로 표시하고 검토자와 시각을 남긴다. */
    public void completeReview(Account reviewer) {
        this.reviewedBy = reviewer;
        this.reviewedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    /** 검토 완료를 푼다. 다시 검토 완료해야 발송할 수 있다. */
    public void releaseReview() {
        this.reviewedBy = null;
        this.reviewedAt = null;
    }

    public boolean isReviewed() {
        return reviewedAt != null;
    }

    /** 발송에 쓸 본문. 고친 글이 있으면 그것, 없으면 AI 원본. */
    public String effectiveBody() {
        return editedBody != null ? editedBody : generatedBody;
    }
}
