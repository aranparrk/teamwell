import { useEffect, useState } from "react";
import styled from "styled-components";

import {
  getCorpExamReminderHistory,
  sendCorpExamReminders,
} from "../../api/corpExamReminderApi";
import { getCorpExamAssignments } from "../../api/examAssignmentApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import Alert from "../../components/feedback/Alert";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import PageHeader from "../../components/layout/PageHeader";
import Pagination from "../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const CURRENT_YEAR = new Date().getFullYear();

const Toolbar = styled.div`
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: var(--space-md);
  margin-block-end: var(--space-md);
  @media (max-width: 40rem) {
    align-items: stretch;
    flex-direction: column;
  }
`;

const Checkbox = styled.input`
  width: 1rem;
  height: 1rem;
  accent-color: var(--color-brand);
`;

const StatusLabel = {
  SENT: "발송 완료",
  FAILED: "발송 실패",
};

const dateTimeFormat = new Intl.DateTimeFormat("ko-KR", {
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
});

function formatDateTime(value) {
  return value ? dateTimeFormat.format(new Date(value)) : "미열람";
}

export default function CorpExamRemindersPage() {
  const breadcrumbs = usePageBreadcrumbs("알림 관리", [{ label: "기업 관리" }]);
  const [candidatePage, setCandidatePage] = useState(0);
  const [historyPage, setHistoryPage] = useState(0);
  const [candidates, setCandidates] = useState(null);
  const [history, setHistory] = useState(null);
  const [selectedIds, setSelectedIds] = useState([]);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(null);
  const [notice, setNotice] = useState("");
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true;
    Promise.all([
      getCorpExamAssignments({
        examYear: CURRENT_YEAR,
        attendanceStatus: "NOT_EXAMINED",
        page: candidatePage,
        size: 20,
      }),
      getCorpExamReminderHistory({ page: historyPage, size: 10 }),
    ])
      .then(([candidateResult, historyResult]) => {
        if (!active) return;
        setCandidates(candidateResult);
        setHistory(historyResult);
        setError(null);
      })
      .catch((requestError) => {
        if (active) setError(requestError);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [candidatePage, historyPage, reload]);

  const candidateColumns = [
    {
      key: "selection",
      header: "선택",
      render: (item) => (
        <Checkbox
          type="checkbox"
          aria-label={`${item.employeeName} 독려 대상 선택`}
          checked={selectedIds.includes(item.assignmentId)}
          onChange={(event) => {
            setSelectedIds((current) =>
              event.target.checked
                ? [...current, item.assignmentId]
                : current.filter((id) => id !== item.assignmentId),
            );
          }}
        />
      ),
    },
    { key: "employeeName", header: "이름" },
    { key: "employeeNo", header: "사번" },
    { key: "department", header: "부서" },
    { key: "dueOn", header: "마감일" },
  ];

  const historyColumns = [
    { key: "employeeName", header: "받는 사람" },
    { key: "employeeNo", header: "사번" },
    {
      key: "deliveryStatus",
      header: "발송 상태",
      render: (item) => StatusLabel[item.deliveryStatus],
    },
    {
      key: "failureReason",
      header: "실패 사유",
      render: (item) => item.failureReason ?? "-",
    },
    {
      key: "readAt",
      header: "확인 시각",
      render: (item) => formatDateTime(item.readAt),
    },
    {
      key: "automatic",
      header: "발송 구분",
      render: (item) => (item.automatic ? "자동" : "수동"),
    },
    {
      key: "sentAt",
      header: "발송 시각",
      render: (item) => formatDateTime(item.sentAt),
    },
  ];

  async function handleSend() {
    setSending(true);
    setNotice("");
    setError(null);
    try {
      const result = await sendCorpExamReminders(selectedIds);
      setSelectedIds([]);
      setNotice(
        `발송 완료 ${result.sentCount}건 · 발송 실패 ${result.failedCount}건`,
      );
      setReload((count) => count + 1);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setSending(false);
    }
  }

  return (
    <>
      <PageHeader title="알림 관리" breadcrumbs={breadcrumbs} />
      {error && (
        <Card>
          <ErrorState
            title="알림 정보를 불러오지 못했어요."
            description={getErrorMessage(error)}
            onRetry={() => {
              setError(null);
              setReload((count) => count + 1);
            }}
          />
        </Card>
      )}
      {notice && <Alert tone="success">{notice}</Alert>}

      <Card title="미수검자 검진 독려">
        <Toolbar>
          <Button
            onClick={handleSend}
            loading={sending}
            disabled={selectedIds.length === 0}
          >
            선택한 {selectedIds.length}명에게 독려 알림 보내기
          </Button>
        </Toolbar>
        {loading && <Skeleton height="12rem" />}
        {!loading && candidates?.items.length === 0 && (
          <EmptyState title="독려할 미수검 직원이 없어요." />
        )}
        {!loading && candidates?.items.length > 0 && (
          <>
            <DataTable
              label="검진 독려 대상자"
              columns={candidateColumns}
              rows={candidates.items}
              getRowKey={(item) => item.assignmentId}
              emptyMessage="독려할 미수검 직원이 없어요."
            />
            <Pagination
              page={candidatePage + 1}
              totalPages={candidates.totalPages}
              onPageChange={(nextPage) => setCandidatePage(nextPage - 1)}
              label="독려 대상 페이지 이동"
            />
          </>
        )}
      </Card>

      <Card title="검진 독려 발송 이력">
        {loading && <Skeleton height="12rem" />}
        {!loading && history?.items.length === 0 && (
          <EmptyState title="검진 독려 발송 이력이 없어요." />
        )}
        {!loading && history?.items.length > 0 && (
          <>
            <DataTable
              label="검진 독려 발송 이력"
              columns={historyColumns}
              rows={history.items}
              getRowKey={(item) => item.notificationId}
            />
            <Pagination
              page={historyPage + 1}
              totalPages={history.totalPages}
              onPageChange={(nextPage) => setHistoryPage(nextPage - 1)}
              label="발송 이력 페이지 이동"
            />
          </>
        )}
      </Card>
    </>
  );
}
