import { useEffect, useState } from "react";
import styled from "styled-components";

import {
  getCorpExamReminderHistory,
  retryCorpExamReminder,
  sendCorpExamReminders,
} from "../../api/corpExamReminderApi";
import { getCorpExamAssignments } from "../../api/examAssignmentApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import Alert from "../../components/feedback/Alert";
import ConfirmDialog from "../../components/feedback/ConfirmDialog";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import Input from "../../components/form/Input";
import Select from "../../components/form/Select";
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

const Filters = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(11rem, 100%), 1fr));
  gap: var(--space-md);
  margin-block-end: var(--space-md);
`;

const FilterField = styled.label`
  display: grid;
  gap: var(--space-xs);
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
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

const NotificationTypeLabel = {
  EXAM_REMINDER: "검진 독려",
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
  const [message, setMessage] = useState("");
  const [confirmAllOpen, setConfirmAllOpen] = useState(false);
  const [retryTarget, setRetryTarget] = useState(null);
  const [retrying, setRetrying] = useState(false);
  const [filters, setFilters] = useState({
    employeeId: "",
    notificationType: "",
    deliveryStatus: "",
    startDate: "",
    endDate: "",
  });
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(null);
  const [notice, setNotice] = useState("");
  const [noticeTone, setNoticeTone] = useState("success");
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let active = true;
    const historyParams = { page: historyPage, size: 10 };
    Object.entries(filters).forEach(([name, value]) => {
      if (value !== "") historyParams[name] = value;
    });
    Promise.all([
      getCorpExamAssignments({
        examYear: CURRENT_YEAR,
        attendanceStatus: "NOT_EXAMINED",
        page: candidatePage,
        size: 20,
      }),
      getCorpExamReminderHistory(historyParams),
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
  }, [candidatePage, filters, historyPage, reload]);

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
      key: "notificationType",
      header: "알림 종류",
      render: (item) => NotificationTypeLabel[item.notificationType],
    },
    { key: "title", header: "제목" },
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
    {
      key: "retry",
      header: "실패 알림",
      render: (item) =>
        item.deliveryStatus === "FAILED" && (
          <Button
            variant="secondary"
            onClick={() => setRetryTarget(item)}
            disabled={retrying}
          >
            다시 보내기
          </Button>
        ),
    },
  ];

  async function handleSend(allNotExamined = false) {
    setSending(true);
    setNotice("");
    setNoticeTone("success");
    setError(null);
    try {
      const result = await sendCorpExamReminders({
        notificationType: "EXAM_REMINDER",
        assignmentIds: allNotExamined ? undefined : selectedIds,
        allNotExamined,
        message: message.trim() || undefined,
      });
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

  function updateFilter(name, value) {
    setFilters((current) => ({ ...current, [name]: value }));
    setHistoryPage(0);
  }

  async function handleRetry() {
    if (!retryTarget) return;
    setRetrying(true);
    setError(null);
    setNotice("");
    try {
      const result = await retryCorpExamReminder(retryTarget.notificationId);
      setRetryTarget(null);
      setNoticeTone(result.deliveryStatus === "SENT" ? "success" : "error");
      setNotice(
        result.deliveryStatus === "SENT"
          ? "다시 발송했습니다."
          : "재발송에 실패했습니다.",
      );
      setReload((count) => count + 1);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setRetrying(false);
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
      {notice && <Alert tone={noticeTone}>{notice}</Alert>}

      <Card title="미수검자 검진 독려">
        <Toolbar>
          <FilterField>
            직접 입력할 알림 문구(선택)
            <Input
              aria-label="알림 문구"
              value={message}
              onChange={(event) => setMessage(event.target.value)}
              placeholder="비우면 기본 문구를 사용합니다."
            />
          </FilterField>
          <Button
            onClick={() => handleSend()}
            loading={sending}
            disabled={selectedIds.length === 0}
          >
            선택한 {selectedIds.length}명에게 보내기
          </Button>
          <Button
            variant="secondary"
            onClick={() => setConfirmAllOpen(true)}
            loading={sending}
            disabled={!candidates?.totalCount}
          >
            전체 미수검자에게 보내기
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
        <Filters>
          <FilterField>
            임직원 ID
            <Input
              type="number"
              min="1"
              aria-label="이력 임직원 ID"
              value={filters.employeeId}
              onChange={(event) =>
                updateFilter("employeeId", event.target.value)
              }
            />
          </FilterField>
          <FilterField>
            알림 종류
            <Select
              aria-label="이력 알림 종류"
              value={filters.notificationType}
              onChange={(event) =>
                updateFilter("notificationType", event.target.value)
              }
              options={[
                { value: "", label: "전체 종류" },
                { value: "EXAM_REMINDER", label: "검진 독려" },
              ]}
            />
          </FilterField>
          <FilterField>
            발송 상태
            <Select
              aria-label="이력 발송 상태"
              value={filters.deliveryStatus}
              onChange={(event) =>
                updateFilter("deliveryStatus", event.target.value)
              }
              options={[
                { value: "", label: "전체 상태" },
                { value: "SENT", label: "발송 완료" },
                { value: "FAILED", label: "발송 실패" },
              ]}
            />
          </FilterField>
          <FilterField>
            시작일
            <Input
              type="date"
              aria-label="이력 시작일"
              value={filters.startDate}
              onChange={(event) =>
                updateFilter("startDate", event.target.value)
              }
            />
          </FilterField>
          <FilterField>
            종료일
            <Input
              type="date"
              aria-label="이력 종료일"
              value={filters.endDate}
              onChange={(event) => updateFilter("endDate", event.target.value)}
            />
          </FilterField>
        </Filters>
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
      <ConfirmDialog
        open={confirmAllOpen}
        title="전체 미수검자에게 발송할까요?"
        onCancel={() => setConfirmAllOpen(false)}
        onConfirm={async () => {
          await handleSend(true);
          setConfirmAllOpen(false);
        }}
        confirmLabel="전체 발송"
        cancelLabel="취소"
        loading={sending}
      >
        올해 정기검진 미수검자 {candidates?.totalCount ?? 0}명에게 검진 독려
        알림을 발송합니다.
      </ConfirmDialog>
      <ConfirmDialog
        open={retryTarget !== null}
        title="실패한 검진 독려 알림을 다시 보낼까요?"
        onCancel={() => setRetryTarget(null)}
        onConfirm={handleRetry}
        confirmLabel="다시 보내기"
        cancelLabel="취소"
        loading={retrying}
      >
        {retryTarget?.employeeName}님의 최근 발송이 실패했습니다. 이 알림을 다시
        보냅니다.
      </ConfirmDialog>
    </>
  );
}
