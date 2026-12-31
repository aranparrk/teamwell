import { useEffect, useState } from "react";
import { Link } from "react-router";
import styled from "styled-components";

import { getCorpDashboard } from "../../api/corpDashboardApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import StatCard from "../../components/display/StatCard";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const Grid = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(17rem, 100%), 1fr));
  gap: var(--space-grid);
`;

const SectionGrid = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(28rem, 100%), 1fr));
  gap: var(--space-grid);
`;

const Summary = styled.div`
  display: grid;
  gap: var(--space-xs);
`;

const Donut = styled.div`
  display: grid;
  place-items: center;
  width: min(100%, 13rem);
  aspect-ratio: 1;
  margin-inline: auto;
  border-radius: var(--radius-full);
  background: conic-gradient(
    var(--color-chart-1) 0deg var(--completion-angle),
    var(--color-chart-track) var(--completion-angle) 360deg
  );

  &::before {
    grid-area: 1 / 1;
    width: 68%;
    aspect-ratio: 1;
    border-radius: var(--radius-full);
    background: var(--color-surface);
    content: "";
  }
`;

const DonutValue = styled.span`
  grid-area: 1 / 1;
  z-index: 1;
  color: var(--color-text-strong);
  font-family: var(--font-family-number);
  font-size: var(--font-size-heading);
  font-weight: var(--font-weight-bold);
  font-variant-numeric: tabular-nums;
`;

const ViewAll = styled(Link)`
  color: var(--color-brand);
  font-size: var(--font-size-caption);
  font-weight: var(--font-weight-medium);
`;

const DeliveryLabel = {
  SENT: "발송 완료",
  FAILED: "발송 실패",
};

const dateFormat = new Intl.DateTimeFormat("ko-KR", {
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

const dateTimeFormat = new Intl.DateTimeFormat("ko-KR", {
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
});

function CompletionCard({ rate }) {
  const percentage = rate == null ? null : rate.toFixed(1);
  const angle = percentage == null ? 0 : percentage * 3.6;

  return (
    <Card title="검진 완료율">
      <Donut
        role="img"
        aria-label={`검진 완료율 ${percentage == null ? "대상 없음" : `${percentage}%`}`}
        style={{ "--completion-angle": `${angle}deg` }}
      >
        <DonutValue>{percentage == null ? "-" : `${percentage}%`}</DonutValue>
      </Donut>
    </Card>
  );
}

function DashboardContent({ data }) {
  const dueSoonColumns = [
    { key: "employeeNo", header: "사번" },
    { key: "employeeName", header: "이름" },
    { key: "department", header: "부서" },
    {
      key: "dueOn",
      header: "검진 마감일",
      render: (item) => dateFormat.format(new Date(`${item.dueOn}T00:00:00`)),
    },
    {
      key: "daysLeft",
      header: "남은 기간",
      render: (item) => `${item.daysLeft}일`,
    },
  ];
  const notificationColumns = [
    { key: "title", header: "알림" },
    { key: "employeeName", header: "받는 사람" },
    {
      key: "deliveryStatus",
      header: "발송 결과",
      render: (item) => DeliveryLabel[item.deliveryStatus],
    },
    {
      key: "sentAt",
      header: "시각",
      render: (item) => dateTimeFormat.format(new Date(item.sentAt)),
    },
  ];

  return (
    <>
      <Grid>
        <StatCard
          label="올해 검진 대상자"
          value={data.examTargetCount}
          unit="명"
          description={`재직 임직원 ${data.totalEmployeeCount}명 · 제외 ${data.excludedCount}명`}
        />
        <StatCard label="수검 완료" value={data.completedCount} unit="명" />
        <StatCard
          label="미수검"
          value={data.notExaminedCount}
          unit="명"
          description={`수검 확인 대기 ${data.pendingConfirmationCount}명`}
        />
      </Grid>

      <CompletionCard rate={data.completionRate} />

      <SectionGrid>
        <Card
          title="검진 마감 임박 미수검자"
          actions={<ViewAll to="/corp/notifications">전체보기</ViewAll>}
        >
          <Summary>
            {data.dueSoon.length ? (
              <DataTable
                label="검진 마감 임박 미수검자"
                columns={dueSoonColumns}
                rows={data.dueSoon}
                getRowKey={(item) => item.assignmentId}
                emptyMessage="마감이 임박한 미수검자가 없어요."
              />
            ) : (
              <EmptyState title="마감이 임박한 미수검자가 없어요." />
            )}
          </Summary>
        </Card>

        <Card
          title="최근 알림 발송 현황"
          actions={<ViewAll to="/corp/notifications">전체보기</ViewAll>}
        >
          <DataTable
            label="최근 알림 발송 현황"
            columns={notificationColumns}
            rows={data.recentNotifications}
            getRowKey={(item) => item.notificationId}
            emptyMessage="최근 알림 발송 내역이 없어요."
          />
        </Card>
      </SectionGrid>
    </>
  );
}

export default function CorpDashboardPage() {
  const breadcrumbs = usePageBreadcrumbs("기업 관리 대시보드");
  const [state, setState] = useState({ status: "loading" });
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let active = true;
    getCorpDashboard()
      .then((data) => {
        if (active) setState({ status: "ready", data });
      })
      .catch((error) => {
        if (active) setState({ status: "error", error });
      });
    return () => {
      active = false;
    };
  }, [retry]);

  return (
    <>
      <PageHeader title="기업 관리 대시보드" breadcrumbs={breadcrumbs} />
      {state.status === "loading" && <Skeleton height="14rem" />}
      {state.status === "error" && (
        <Card>
          <ErrorState
            title="기업 대시보드를 불러오지 못했어요."
            description={getErrorMessage(state.error)}
            onRetry={() => {
              setState({ status: "loading" });
              setRetry((count) => count + 1);
            }}
          />
        </Card>
      )}
      {state.status === "ready" && <DashboardContent data={state.data} />}
    </>
  );
}
