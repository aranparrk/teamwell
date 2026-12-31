import { useNavigate, useParams } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import ProgressBar from "../../../components/display/ProgressBar";
import Alert from "../../../components/feedback/Alert";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import Checkbox from "../../../components/form/Checkbox";
import PageHeader from "../../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import { formatDateTime } from "../submission/reviewStatus";
import CaseStatusBadge from "./CaseStatusBadge";
import { isClosedCase } from "./caseStatus";
import ConsultationSchedule from "./ConsultationSchedule";
import useMyGuidance from "./useMyGuidance";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const Stack = styled.div`
  display: grid;
  gap: var(--space-lg);
`;

const Muted = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
`;

// 보건 담당자가 쓴 줄바꿈을 그대로 보여 준다.
const Body = styled.p`
  white-space: pre-wrap;
  overflow-wrap: anywhere;
`;

const Items = styled.ul`
  display: grid;
  gap: var(--space-md);
  margin: 0;
  padding: 0;
  list-style: none;
`;

function Checklist({ items, closed, onCheck }) {
  if (items.length === 0) {
    return <Muted>이 안내에는 실천 항목이 없어요.</Muted>;
  }
  const completedCount = items.filter(({ completedAt }) => completedAt).length;
  return (
    <Stack>
      <p>
        {items.length}개 중 {completedCount}개 완료
      </p>
      <ProgressBar
        label="실천 항목 완료 정도"
        value={completedCount}
        max={items.length}
      />
      <Items>
        {items.map(({ itemId, text, completedAt }) => (
          <li key={itemId}>
            <Checkbox
              label={text}
              checked={completedAt !== null}
              disabled={closed}
              onChange={(event) => onCheck(itemId, event.target.checked)}
            />
            {completedAt && <Muted>{formatDateTime(completedAt)} 완료</Muted>}
          </li>
        ))}
      </Items>
      <Muted>
        {closed
          ? "끝난 사후관리라 실천 항목을 바꿀 수 없어요."
          : "모두 완료해도 사후관리가 바로 끝나지는 않아요. 보건 담당자가 확인한 뒤 마무리해요."}
      </Muted>
    </Stack>
  );
}

/**
 * 사후관리 안내 상세(EMP-03, /me/guidance/:notificationId). 웹 알림을 누르면 이 주소로 온다.
 */
export default function GuidanceDetailPage() {
  const title = "안내 상세";
  const breadcrumbs = usePageBreadcrumbs(title, [{ label: "사후관리 안내" }]);
  const navigate = useNavigate();
  const { notificationId } = useParams();
  const { status, guidance, errorMessage, checkError, checkItem, reload } =
    useMyGuidance(notificationId);

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Sections>
        {status === "loading" && (
          <Skeleton height="var(--layout-chart-height)" />
        )}
        {status === "error" && (
          <Card>
            <ErrorState
              title="안내를 불러오지 못했어요."
              description={errorMessage}
              onRetry={reload}
            />
          </Card>
        )}
        {checkError && <Alert tone="error">{checkError}</Alert>}
        {status === "success" && (
          <>
            <Card
              title={guidance.title}
              actions={<CaseStatusBadge status={guidance.caseStatus} />}
            >
              <Stack>
                <Muted>{formatDateTime(guidance.sentAt)}에 받음</Muted>
                <Body>{guidance.body}</Body>
              </Stack>
            </Card>
            <Card title="실천 체크리스트">
              <Checklist
                items={guidance.checklistItems}
                closed={isClosedCase(guidance.caseStatus)}
                onCheck={checkItem}
              />
            </Card>
            <Card title="상담 일정">
              <ConsultationSchedule caseId={guidance.caseId} />
            </Card>
          </>
        )}
        <div>
          <Button variant="secondary" onClick={() => navigate("/me/guidance")}>
            목록으로
          </Button>
        </div>
      </Sections>
    </>
  );
}
