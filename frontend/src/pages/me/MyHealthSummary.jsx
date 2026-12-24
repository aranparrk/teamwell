import { Bell, CalendarCheck, ClipboardList, HeartPulse } from "lucide-react";
import styled from "styled-components";
import Card from "../../components/display/Card";
import StatCard from "../../components/display/StatCard";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import { ATTENDANCE_STATUS_VIEW, formatDate } from "./examScheduleUtils";
import { formatDateTime } from "./submission/reviewStatus";
import useMyDashboard from "./useMyDashboard";

const Grid = styled.section`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(240px, 100%), 1fr));
  gap: var(--space-grid);

  /* PC에서는 카드 네 개를 한 줄에 둔다. */
  @media (min-width: 1200px) {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
`;

// 숫자가 아닌 상태·날짜는 숫자용 큰 글자 대신 본문 제목 크기로 보여 준다.
const TextValue = styled.span`
  font-family: var(--font-family-base);
  font-size: var(--font-size-subtitle);
  line-height: var(--line-height-subtitle);
`;

function getExamView(exam) {
  if (!exam) {
    return { value: "없음", description: "올해 정기검진 일정이 없어요." };
  }
  return {
    // 모르는 상태 값이 오면 값을 그대로 보여 준다.
    value:
      ATTENDANCE_STATUS_VIEW[exam.attendanceStatus]?.label ??
      exam.attendanceStatus,
    description: `제출 기한 ${formatDate(exam.dueOn)}`,
  };
}

function getFollowUpDescription({
  activeCaseCount,
  checklistTotal,
  checklistCompleted,
}) {
  if (activeCaseCount === 0) return "진행 중인 사후관리가 없어요.";
  if (checklistTotal === 0) return "등록된 실천 항목이 없어요.";
  return `실천 항목 ${checklistTotal}개 중 ${checklistCompleted}개 완료`;
}

/**
 * 나의 건강 홈의 요약 카드(API-EMP-001): 올해 정기검진, 사후관리, 다음 상담, 읽지 않은 알림.
 * 검진 일정과 따로 불러와, 한쪽이 실패해도 다른 쪽은 그대로 보인다.
 */
export default function MyHealthSummary() {
  const { status, dashboard, errorMessage, reload } = useMyDashboard();

  if (status === "loading") {
    return (
      <Grid aria-busy="true" aria-label="내 건강 요약을 불러오는 중">
        {["exam", "followUp", "consultation", "notification"].map((key) => (
          <Skeleton key={key} height="var(--layout-stat-height)" />
        ))}
      </Grid>
    );
  }

  if (status === "error") {
    return (
      <Card>
        <ErrorState
          title="내 건강 요약을 불러오지 못했어요."
          description={errorMessage}
          onRetry={reload}
        />
      </Card>
    );
  }

  const { currentExam, followUp, nextConsultation, unreadNotificationCount } =
    dashboard;
  const exam = getExamView(currentExam);

  return (
    <Grid aria-label="내 건강 요약">
      <StatCard
        label="올해 정기검진"
        icon={HeartPulse}
        value={<TextValue>{exam.value}</TextValue>}
        description={exam.description}
      />
      <StatCard
        label="진행 중인 사후관리"
        icon={ClipboardList}
        value={followUp.activeCaseCount}
        unit="건"
        description={getFollowUpDescription(followUp)}
      />
      <StatCard
        label="다음 상담"
        icon={CalendarCheck}
        value={
          <TextValue>
            {nextConsultation
              ? formatDateTime(nextConsultation.scheduledAt)
              : "없음"}
          </TextValue>
        }
        description={nextConsultation?.location ?? "예정된 상담이 없어요."}
      />
      <StatCard
        label="읽지 않은 알림"
        icon={Bell}
        value={unreadNotificationCount}
        unit="건"
        description={
          unreadNotificationCount === 0
            ? "모든 알림을 확인했어요."
            : "아직 확인하지 않은 알림이 있어요."
        }
      />
    </Grid>
  );
}
