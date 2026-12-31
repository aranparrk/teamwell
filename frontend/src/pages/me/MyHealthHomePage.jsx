import { useState } from "react";
import styled from "styled-components";
import Card from "../../components/display/Card";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Toast from "../../components/feedback/Toast";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";
import ExamDateReportModal from "./ExamDateReportModal";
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
 * 나의 건강 홈(EMP-01, /me). 요약 카드(#98), 검진 일정(#94)과 검진일 신고(#100), 최근 검진 결과(#99) 영역이 있다.
 */
export default function MyHealthHomePage() {
  const title = "나의 건강 홈";
  const breadcrumbs = usePageBreadcrumbs(title);
  const { status, items, errorMessage, reload } = useExamAssignments();
  const [reportTarget, setReportTarget] = useState(null);
  const [toast, setToast] = useState(null);
  const [summaryVersion, setSummaryVersion] = useState(0);

  // 신고하면 요약 카드의 수검 상태도 바뀌므로 일정과 요약을 함께 다시 불러온다.
  const closeAndRefresh = (nextToast) => {
    setReportTarget(null);
    setToast(nextToast);
    setSummaryVersion((version) => version + 1);
    reload();
  };

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />

      <Sections>
        <MyHealthSummary key={summaryVersion} />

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
            <ExamScheduleList
              items={items}
              onReportDate={(assignment) => {
                setToast(null);
                setReportTarget(assignment);
              }}
            />
          </>
        )}

        <RecentExamResult />
      </Sections>

      {reportTarget && (
        <ExamDateReportModal
          assignment={reportTarget}
          onClose={() => setReportTarget(null)}
          onReported={() =>
            closeAndRefresh({
              tone: "success",
              message: "검진일을 신고했어요. 인사 담당자가 확인할 예정이에요.",
            })
          }
          onUnavailable={(message) =>
            closeAndRefresh({ tone: "error", message })
          }
        />
      )}
      <Toast tone={toast?.tone} onDismiss={() => setToast(null)}>
        {toast?.message}
      </Toast>
    </>
  );
}
