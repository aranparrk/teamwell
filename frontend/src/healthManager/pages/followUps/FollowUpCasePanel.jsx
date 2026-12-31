import { useState } from "react";
import { useNavigate } from "react-router";
import styled from "styled-components";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Spinner from "../../../components/feedback/Spinner";
import Button from "../../../components/form/Button";
import { getErrorMessage } from "../../../api/errorMessage";
import { createFollowUpDraft } from "../../../api/followUpDraftApi";
import {
  Badge,
  FollowUpStatus,
  JudgmentBadges,
  ReadBadge,
  OwnRecordBadge,
  SelfHandledBadge,
} from "../../components/Badges";
import ResultItems from "../../components/ResultItems";
import SidePanel from "../../components/SidePanel";
import {
  Body,
  Card,
  Muted,
  Row,
  SectionTitle,
  Stack,
} from "../../components/ui";
import { PATHS } from "../../paths";
import { formatDate } from "../../rules";
import {
  REVIEW_STATUSES,
  formatSubmittedAt,
} from "../examResults/examResultLabels";
import AdditionalExamReminder from "./AdditionalExamReminder";
import CloseCaseActions from "./CloseCaseActions";
import ConsultationSection from "./ConsultationSection";
import { DELIVERY_STATUSES } from "./followUpLabels";

const List = styled.ul`
  display: grid;
  gap: var(--space-sm);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const CLOSURE_REASONS = { CONFIRMED: "확인 완료", RESIGNED: "퇴사" };

function Section({ title, empty, items, children }) {
  return (
    <Stack $gap="sm">
      <SectionTitle>{title}</SectionTitle>
      {items.length === 0 ? <Muted>{empty}</Muted> : <List>{children}</List>}
    </Stack>
  );
}

// 완료·취소된 건에는 안내를 보낼 수 없어서 초안도 만들 수 없다.
const DRAFTABLE_STATUSES = ["PENDING", "IN_PROGRESS"];

/**
 * "AI 초안 만들기". AI가 답할 때까지 최대 1분 걸리니 기다리는 동안 버튼을 막고,
 * 만들어지면 검토 화면으로 보낸다. 실패하면 서버 문구(예: AI 서비스 오류 503)를 그대로 보여 준다.
 */
function DraftCreateAction({ caseId }) {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const create = async () => {
    setBusy(true);
    setError("");
    try {
      await createFollowUpDraft(caseId);
      navigate(PATHS.AI_REVIEW);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setBusy(false);
    }
  };

  return (
    <Stack $gap="sm">
      <Row>
        <Button disabled={busy} onClick={create}>
          AI 초안 만들기
        </Button>
        {busy && <Muted>AI가 초안을 만들고 있어요. 최대 1분 걸려요.</Muted>}
      </Row>
      {error && <Alert tone="error">{error}</Alert>}
    </Stack>
  );
}

function PanelBody({ detail, onClosed, onStale }) {
  const {
    employee,
    drafts,
    guidances,
    additionalExams,
    consultations,
    checklistItems,
    selfHandlingBlocked: blocked,
  } = detail;

  return (
    <Stack $gap="section">
      <Alert>이 창을 열면 근거 결과지의 열람 기록이 남습니다.</Alert>
      {blocked && (
        <Alert tone="warning">
          다른 보건 담당자가 있어 본인 건은 직접 처리할 수 없어요.
        </Alert>
      )}

      <Card>
        <Row $justify="space-between">
          <div>
            <SectionTitle>{employee.name}</SectionTitle>
            <Muted>
              {employee.employeeNo} · {employee.department ?? "부서 없음"}
            </Muted>
          </div>
          <Row>
            {detail.ownRecord && <OwnRecordBadge />}
            {detail.selfHandled && <SelfHandledBadge />}
            <FollowUpStatus status={detail.status} />
          </Row>
        </Row>
        <JudgmentBadges codes={detail.judgments} />
      </Card>

      <Stack $gap="sm">
        <SectionTitle>지정 정보</SectionTitle>
        <Muted>지정 사유: {detail.designationReason ?? "-"}</Muted>
        <Muted>
          지정한 사람 {detail.designatedByName ?? "-"} · 담당자{" "}
          {detail.assignedToName ?? "-"} · 지정일{" "}
          {formatSubmittedAt(detail.designatedAt)}
        </Muted>
        {detail.completedAt && (
          <Muted>
            관리 완료 {formatSubmittedAt(detail.completedAt)} (
            {CLOSURE_REASONS[detail.closureReason] ?? "-"})
            {detail.closureNote ? ` · ${detail.closureNote}` : ""}
          </Muted>
        )}
        {detail.canceledAt && (
          <Muted>
            지정 취소 {formatSubmittedAt(detail.canceledAt)}
            {detail.closureNote ? ` · ${detail.closureNote}` : ""}
          </Muted>
        )}
        {!blocked && (
          <CloseCaseActions
            detail={detail}
            onClosed={onClosed}
            onStale={onStale}
          />
        )}
      </Stack>

      {detail.items.length > 0 && (
        <Stack $gap="sm">
          <SectionTitle>주요 검진 수치</SectionTitle>
          <ResultItems items={detail.items} />
        </Stack>
      )}

      {detail.overallFinding && (
        <Stack $gap="sm">
          <SectionTitle>종합 소견 (의사가 쓴 원문)</SectionTitle>
          <Body>{detail.overallFinding}</Body>
        </Stack>
      )}

      <Section
        title="보낸 안내"
        empty="아직 보낸 안내가 없어요."
        items={guidances}
      >
        {guidances.map((guidance) => (
          <li key={guidance.notificationId}>
            <Row>
              <strong>{guidance.title}</strong>
              <Badge
                tone={
                  guidance.deliveryStatus === "FAILED" ? "danger" : "neutral"
                }
              >
                {DELIVERY_STATUSES[guidance.deliveryStatus] ?? "발송 전"}
              </Badge>
              {guidance.deliveryStatus === "SENT" && (
                <ReadBadge isRead={guidance.readAt != null} />
              )}
            </Row>
            <Muted>
              보낸 시각{" "}
              {guidance.sentAt ? formatSubmittedAt(guidance.sentAt) : "-"}
            </Muted>
          </li>
        ))}
      </Section>

      <Section title="안내문 초안" empty="만든 초안이 없어요." items={drafts}>
        {drafts.map((draft) => (
          <li key={draft.draftId}>
            <Muted>
              {formatSubmittedAt(draft.createdAt)} 작성 ·{" "}
              {draft.reviewedAt ? "검토 완료" : "검토 전"} ·{" "}
              {draft.sent ? "발송함" : "아직 안 보냄"}
            </Muted>
          </li>
        ))}
      </Section>
      {!blocked && DRAFTABLE_STATUSES.includes(detail.status) && (
        <DraftCreateAction caseId={detail.caseId} />
      )}

      <Section
        title="추가검진"
        empty="요청한 추가검진이 없어요."
        items={additionalExams}
      >
        {additionalExams.map((exam) => (
          <li key={exam.assignmentId}>
            <Row>
              <strong>{exam.roundNo}회차</strong>
              <Muted>제출 기한 {formatDate(exam.dueOn)}</Muted>
              {exam.reviewStatus ? (
                <Badge tone={REVIEW_STATUSES[exam.reviewStatus].tone}>
                  {REVIEW_STATUSES[exam.reviewStatus].label}
                </Badge>
              ) : (
                <Badge tone="neutral">제출 전</Badge>
              )}
            </Row>
            {!blocked && (
              <AdditionalExamReminder caseStatus={detail.status} exam={exam} />
            )}
          </li>
        ))}
      </Section>

      <ConsultationSection
        caseId={detail.caseId}
        status={detail.status}
        blocked={blocked}
        initialConsultations={consultations}
      />

      <Section
        title="직원 체크리스트"
        empty="직원에게 전달한 체크리스트가 없어요."
        items={checklistItems}
      >
        {checklistItems.map((item) => (
          <li key={item.itemId}>
            {item.completedAt ? "완료" : "미완료"} · {item.itemText}
          </li>
        ))}
      </Section>
    </Stack>
  );
}

/**
 * 사후관리 대상 상세 창. state는 { status: "loading" | "ready" | "error", data, error }.
 * 상세는 서버가 열람 기록을 남기므로, 창을 열 때 한 번만 불러온다(부르는 쪽은 클릭 처리에서 호출).
 */
export default function FollowUpCasePanel({
  state,
  onRetry,
  onClose,
  onClosed,
  onStale,
}) {
  return (
    <SidePanel
      title="사후관리 대상 상세"
      description="지정 정보와 안내 이력을 확인하세요."
      onClose={onClose}
    >
      {state.status === "loading" && (
        <Spinner label="대상자 정보를 불러오고 있어요." />
      )}
      {state.status === "error" && (
        <ErrorState
          title="대상자 정보를 불러오지 못했어요."
          description={getErrorMessage(state.error)}
          onRetry={onRetry}
        />
      )}
      {state.status === "ready" && (
        <PanelBody detail={state.data} onClosed={onClosed} onStale={onStale} />
      )}
    </SidePanel>
  );
}
