import styled from "styled-components";
import StatusBadge from "../../../components/display/StatusBadge";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import { formatDateTime } from "../submission/reviewStatus";
import useCaseConsultations from "./useCaseConsultations";

const CONSULTATION_STATUS_VIEW = {
  SCHEDULED: { label: "예정", tone: "info" },
  COMPLETED: { label: "상담 완료", tone: "success" },
  CANCELED: { label: "취소됨", tone: "neutral" },
};

const List = styled.ul`
  display: grid;
  gap: var(--space-lg);
  margin: 0;
  padding: 0;
  list-style: none;
`;

const Row = styled.li`
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
`;

const Muted = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
  overflow-wrap: anywhere;
`;

/**
 * 안내 상세의 상담 일정(EMP-03-04). 보기만 하고, 등록·완료·취소는 보건 담당자가 한다.
 * 안내와 따로 불러와, 상담 조회가 실패해도 안내 본문은 그대로 보인다.
 * @param {{ caseId: number }} props
 */
export default function ConsultationSchedule({ caseId }) {
  const { status, items, errorMessage, reload } = useCaseConsultations(caseId);

  if (status === "loading") {
    return <Skeleton height="var(--layout-stat-height)" />;
  }
  if (status === "error") {
    return (
      <ErrorState
        title="상담 일정을 불러오지 못했어요."
        description={errorMessage}
        onRetry={reload}
      />
    );
  }
  if (items.length === 0) {
    return <Muted>등록된 상담 일정이 없어요.</Muted>;
  }
  return (
    <List>
      {items.map(
        ({ consultationId, scheduledAt, location, status: itemStatus }) => {
          // 모르는 상태 값이 오면 값을 그대로 보여 준다.
          const view = CONSULTATION_STATUS_VIEW[itemStatus];
          return (
            <Row key={consultationId}>
              <div>
                <p>{formatDateTime(scheduledAt)}</p>
                <Muted>{location}</Muted>
              </div>
              <StatusBadge tone={view?.tone ?? "neutral"}>
                {view?.label ?? itemStatus}
              </StatusBadge>
            </Row>
          );
        },
      )}
    </List>
  );
}
