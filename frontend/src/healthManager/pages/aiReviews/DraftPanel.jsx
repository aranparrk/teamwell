import { useState } from "react";
import styled from "styled-components";
import { getErrorMessage } from "../../../api/errorMessage";
import { updateFollowUpDraft } from "../../../api/followUpDraftApi";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import FormField from "../../../components/form/FormField";
import Textarea from "../../../components/form/Textarea";
import {
  Badge,
  FollowUpStatus,
  JudgmentBadges,
  OwnRecordBadge,
} from "../../components/Badges";
import SidePanel from "../../components/SidePanel";
import {
  Body,
  Card,
  Muted,
  Row,
  SectionTitle,
  Stack,
} from "../../components/ui";
import { formatDate } from "../../rules";
import {
  GUIDANCE_BODY_MAX_LENGTH,
  NAME_PLACEHOLDER_TEXT,
  formatSourceReference,
} from "./aiReviewLabels";
import SendGuidanceModal from "./SendGuidanceModal";

const References = styled.ul`
  display: grid;
  gap: var(--space-xs);
  margin: 0;
  padding-inline-start: var(--space-lg);
`;

function sentNotice(result) {
  const { additionalExam } = result;
  return additionalExam
    ? `안내를 보냈어요. 병원 검사 결과지 제출 기한은 ${formatDate(additionalExam.dueOn)}이에요.`
    : "안내를 보냈어요.";
}

/**
 * 초안을 읽고 고치고 검토 완료한 뒤 보내는 곳. 서버에 저장된 값(saved)과 고치는 중인 글(text)을 따로 들고,
 * 저장하지 않은 수정이 있으면 검토 완료로 보지 않아 보내기를 막는다.
 */
function DraftEditor({ detail, onSent }) {
  const initialBody = detail.editedBody ?? detail.generatedBody;
  const [text, setText] = useState(initialBody);
  const [saved, setSaved] = useState({
    body: initialBody,
    reviewedAt: detail.reviewedAt,
  });
  const [caseStatus, setCaseStatus] = useState(detail.caseStatus);
  const [sent, setSent] = useState(detail.sent);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [sending, setSending] = useState(false);

  const blocked = detail.selfHandlingBlocked;
  const manual = detail.source === "MANUAL";
  // 완료·취소된 건에는 저장도 발송도 할 수 없어 읽기만 한다.
  const closed = !["PENDING", "IN_PROGRESS"].includes(caseStatus);
  const dirty = text !== saved.body;
  const reviewed = saved.reviewedAt != null && !dirty;
  const references = detail.sourceReferences ?? [];

  const save = async (reviewCompleted) => {
    if (!text.trim()) {
      setError("안내문을 입력해 주세요.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      // 서버에 저장된 글에서 고친 게 있을 때만 editedBody를 보낸다.
      // 안 고치고 검토 완료만 누르면 AI 원본이 수정본으로 복사되지 않게 reviewCompleted만 보낸다.
      const result = await updateFollowUpDraft(detail.draftId, {
        ...(dirty && { editedBody: text }),
        ...(reviewCompleted && { reviewCompleted: true }),
      });
      setSaved({
        body: result.editedBody ?? text,
        reviewedAt: result.reviewedAt,
      });
      setNotice(
        result.reviewedAt
          ? "검토를 완료했어요. 이제 안내를 보낼 수 있어요."
          : "임시 저장했어요. 검토 완료를 눌러야 보낼 수 있어요.",
      );
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  };

  const handleSent = (result) => {
    setSending(false);
    setSent(true);
    setCaseStatus(result.caseStatus);
    setError("");
    setNotice(sentNotice(result));
    onSent();
  };

  return (
    <Stack $gap="section">
      <Alert>이 창을 열면 근거 결과지의 열람 기록이 남습니다.</Alert>

      <Card>
        <Row $justify="space-between">
          <SectionTitle>{detail.employeeName}</SectionTitle>
          <Row>
            {manual && <Badge tone="neutral">직접 작성</Badge>}
            {detail.ownRecord && <OwnRecordBadge />}
            <FollowUpStatus status={caseStatus} />
          </Row>
        </Row>
        <JudgmentBadges codes={detail.judgments} />
      </Card>

      {detail.overallFinding && (
        <Stack $gap="sm">
          <SectionTitle>종합 소견 (의사가 쓴 원문)</SectionTitle>
          <Body>{detail.overallFinding}</Body>
        </Stack>
      )}

      {!manual && (
        <>
          <Stack $gap="sm">
            <SectionTitle>AI 요약</SectionTitle>
            <Body>{detail.aiSummary ?? "AI 요약이 없어요."}</Body>
          </Stack>

          <Stack $gap="sm">
            <SectionTitle>참고 근거</SectionTitle>
            {references.length === 0 ? (
              <Muted>AI가 알려 준 참고 근거가 없어요.</Muted>
            ) : (
              <References>
                {references.map((reference, index) => (
                  <li key={index}>{formatSourceReference(reference, index)}</li>
                ))}
              </References>
            )}
          </Stack>

          <Stack $gap="sm">
            <SectionTitle>AI 원본 안내문</SectionTitle>
            <Body>{detail.generatedBody}</Body>
            <Muted>AI 원본은 고칠 수 없어요. 아래 칸에서 고쳐 쓰세요.</Muted>
          </Stack>
        </>
      )}

      <Stack $gap="sm">
        <Row $justify="space-between">
          <SectionTitle>보낼 안내문</SectionTitle>
          {sent ? (
            <Badge tone="neutral">발송함</Badge>
          ) : (
            <Badge tone={reviewed ? "success" : "warning"}>
              {reviewed ? "검토 완료" : dirty ? "저장 전" : "검토 전"}
            </Badge>
          )}
        </Row>
        <FormField
          label="안내문"
          helperText={`${text.length} / ${GUIDANCE_BODY_MAX_LENGTH}자 · ${NAME_PLACEHOLDER_TEXT}은 보낼 때 직원 이름으로 바뀌어요.`}
        >
          <Textarea
            rows={10}
            value={text}
            maxLength={GUIDANCE_BODY_MAX_LENGTH}
            readOnly={sent || blocked || closed}
            disabled={busy}
            onChange={(event) => setText(event.target.value)}
          />
        </FormField>
        {sent && !closed && (
          <Muted>
            이미 안내를 보낸 초안이라 고칠 수 없어요. 같은 글로 재안내만 보낼 수
            있어요.
          </Muted>
        )}
        {dirty && !sent && !closed && (
          <Muted>고친 내용을 저장하고 검토 완료해야 보낼 수 있어요.</Muted>
        )}
        {blocked && (
          <Muted>
            다른 보건 담당자가 있어 본인 건의 안내는 직접 처리할 수 없어요.
          </Muted>
        )}
        {error && <Alert tone="error">{error}</Alert>}
        {notice && <Alert tone="success">{notice}</Alert>}
        {closed ? (
          <Muted>
            완료되었거나 지정이 취소된 건이라 안내를 보낼 수 없어요.
          </Muted>
        ) : (
          <Row>
            {!sent && (
              <>
                <Button
                  variant="secondary"
                  disabled={blocked || busy || !dirty}
                  onClick={() => save(false)}
                >
                  임시 저장
                </Button>
                <Button
                  variant="secondary"
                  disabled={blocked || busy || reviewed}
                  onClick={() => save(true)}
                >
                  검토 완료
                </Button>
              </>
            )}
            <Button
              disabled={blocked || busy || !reviewed}
              onClick={() => setSending(true)}
            >
              {caseStatus === "PENDING" ? "안내 보내기" : "재안내 보내기"}
            </Button>
          </Row>
        )}
      </Stack>

      {sending && (
        <SendGuidanceModal
          detail={detail}
          caseStatus={caseStatus}
          onClose={() => setSending(false)}
          onSent={handleSent}
        />
      )}
    </Stack>
  );
}

/**
 * 안내 초안 상세 창. state는 { status: "loading" | "ready" | "error", data, error }.
 * 상세는 서버가 열람 기록을 남기므로, 창을 열 때 한 번만 불러온다(부르는 쪽은 클릭 처리에서 호출).
 * onSent는 안내를 보낸 뒤 목록을 다시 받게 알려 준다.
 */
export default function DraftPanel({ state, onRetry, onClose, onSent }) {
  return (
    <SidePanel
      title="안내 초안 검토"
      description="안내문을 읽고 고친 뒤 검토 완료하고 보내세요."
      onClose={onClose}
    >
      {state.status === "loading" && (
        <Spinner label="안내 초안을 불러오고 있어요." />
      )}
      {state.status === "error" && (
        <ErrorState
          title="안내 초안을 불러오지 못했어요."
          description={getErrorMessage(state.error)}
          onRetry={onRetry}
        />
      )}
      {state.status === "ready" && (
        <DraftEditor detail={state.data} onSent={onSent} />
      )}
    </SidePanel>
  );
}
