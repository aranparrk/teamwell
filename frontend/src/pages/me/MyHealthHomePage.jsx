import styled from "styled-components";
import Card from "../../components/display/Card";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";
import ExamScheduleBanner from "./ExamScheduleBanner";
import ExamScheduleList from "./ExamScheduleList";
import MyHealthSummary from "./MyHealthSummary";
import RecentExamResult from "./result/RecentExamResult";
import { pickCurrentAssignment } from "./examScheduleUtils";
import useExamAssignments from "./useExamAssignments";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

/**
 * 나의 건강 홈(EMP-01, /me). 요약 카드(#98), 검진 일정(#94), 최근 검진 결과(#99) 영역이 있다.
 */
export default function MyHealthHomePage() {
  const title = "나의 건강 홈";
  const breadcrumbs = usePageBreadcrumbs(title);
  const { status, items, errorMessage, reload } = useExamAssignments();

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />

      <Sections>
        <MyHealthSummary />

        {status === "loading" && (
          <Sections aria-busy="true" aria-label="검진 일정을 불러오는 중">
            <Skeleton height="var(--layout-stat-height)" />
            <Skeleton height="var(--layout-chart-height)" />
          </Sections>
        )}

        {status === "error" && (
          <Card>
            <ErrorState
              title="검진 일정을 불러오지 못했어요."
              description={errorMessage}
              onRetry={reload}
            />
          </Card>
        )}

        {status === "success" && (
          <>
            <ExamScheduleBanner assignment={pickCurrentAssignment(items)} />
            <ExamScheduleList items={items} />
          </>
        )}

        <RecentExamResult />
      </Sections>
    </>
  );
}
