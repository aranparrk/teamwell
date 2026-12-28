import { useCallback, useEffect, useState } from "react";
import styled from "styled-components";
import {
  assignRegularExamTargets,
  getCorpExamAssignments,
  patchExamAssignmentDueDate,
} from "../../api/examAssignmentApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import Alert from "../../components/feedback/Alert";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import Input from "../../components/form/Input";
import Select from "../../components/form/Select";
import PageHeader from "../../components/layout/PageHeader";
import Pagination from "../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const Filters = styled.div`
  display: grid;
  grid-template-columns: repeat(4, minmax(9rem, 1fr));
  gap: var(--space-md);
  margin-block-end: var(--space-lg);
  @media (max-width: 48rem) {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
`;
const DueDateEditor = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  min-width: 15rem;
`;
const STATUS_LABELS = {
  NOT_EXAMINED: "미수검",
  PENDING_CONFIRMATION: "확인 대기",
  COMPLETED: "수검 완료",
  EXCLUDED: "제외",
};
const REVIEW_LABELS = {
  EXTRACTING: "분석 중",
  PENDING_REVIEW: "확인 대기",
  APPROVED: "승인",
  REJECTED: "반려",
};
const STATUS_OPTIONS = Object.entries(STATUS_LABELS).map(([value, label]) => ({
  value,
  label,
}));
const REVIEW_OPTIONS = Object.entries(REVIEW_LABELS).map(([value, label]) => ({
  value,
  label,
}));

export default function CorpExamAssignmentsPage() {
  const breadcrumbs = usePageBreadcrumbs("검진 대상 관리", [
    { label: "기업 관리" },
  ]);
  const [filters, setFilters] = useState({
    department: "",
    jobTitle: "",
    attendanceStatus: "",
    reviewStatus: "",
  });
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [loadState, setLoadState] = useState("loading");
  const [errorMessage, setErrorMessage] = useState("");
  const [notice, setNotice] = useState("");
  const [reload, setReload] = useState(0);
  const [working, setWorking] = useState(false);

  const refresh = useCallback(() => {
    setLoadState("loading");
    setReload((count) => count + 1);
  }, []);
  useEffect(() => {
    let active = true;
    getCorpExamAssignments({ ...filters, page, size: 20 })
      .then((data) => {
        if (active) {
          setResult(data);
          setLoadState("success");
        }
      })
      .catch((error) => {
        if (active) {
          setErrorMessage(getErrorMessage(error));
          setLoadState("error");
        }
      });
    return () => {
      active = false;
    };
  }, [filters, page, reload]);

  function changeFilter(name, value) {
    setLoadState("loading");
    setFilters((current) => ({ ...current, [name]: value }));
    setPage(0);
  }

  async function assignTargets() {
    setWorking(true);
    setNotice("");
    try {
      const response = await assignRegularExamTargets();
      setNotice(
        `${response.examYear}년 정기검진 대상 ${response.createdCount}명을 추가했습니다. 이미 지정된 ${response.skippedCount}명은 건너뛰었습니다.`,
      );
      refresh();
    } catch (error) {
      setNotice(getErrorMessage(error));
    } finally {
      setWorking(false);
    }
  }

  async function updateDueDate(assignmentId, dueOn) {
    setWorking(true);
    setNotice("");
    try {
      await patchExamAssignmentDueDate(assignmentId, dueOn || null);
      setNotice("검진 마감일을 저장했습니다.");
      refresh();
    } catch (error) {
      setNotice(getErrorMessage(error));
    } finally {
      setWorking(false);
    }
  }

  const columns = [
    { key: "employeeNo", header: "사번" },
    { key: "name", header: "이름" },
    { key: "department", header: "부서" },
    { key: "jobTitle", header: "직급" },
    {
      key: "attendanceStatus",
      header: "수검 상태",
      render: (item) => STATUS_LABELS[item.attendanceStatus] ?? "-",
    },
    {
      key: "pdfSubmitted",
      header: "결과지",
      render: (item) => (item.pdfSubmitted ? "제출" : "미제출"),
    },
    {
      key: "reviewStatus",
      header: "검수 상태",
      render: (item) => REVIEW_LABELS[item.reviewStatus] ?? "-",
    },
    {
      key: "dueOn",
      header: "마감일",
      render: (item) => (
        <DueDateEditor>
          <Input
            aria-label={`${item.name} 마감일`}
            type="date"
            defaultValue={item.dueOn ?? ""}
            disabled={working}
          />
          <Button
            size="sm"
            variant="secondary"
            disabled={working}
            onClick={(event) => {
              const input =
                event.currentTarget.parentElement.querySelector("input");
              updateDueDate(item.assignmentId, input.value);
            }}
          >
            저장
          </Button>
        </DueDateEditor>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        title="검진 대상 관리"
        description="올해 정기검진 대상을 정하고 직원별 수검 현황과 마감일을 관리합니다."
        breadcrumbs={breadcrumbs}
        actions={
          <Button onClick={assignTargets} disabled={working}>
            {working ? "처리 중…" : "올해 대상 지정"}
          </Button>
        }
      />
      {notice && <Alert>{notice}</Alert>}
      <Card title="정기검진 대상">
        <Filters>
          <Input
            aria-label="부서 필터"
            placeholder="부서"
            value={filters.department}
            onChange={(event) => changeFilter("department", event.target.value)}
          />
          <Input
            aria-label="직급 필터"
            placeholder="직급"
            value={filters.jobTitle}
            onChange={(event) => changeFilter("jobTitle", event.target.value)}
          />
          <Select
            aria-label="수검 상태 필터"
            value={filters.attendanceStatus}
            onChange={(event) =>
              changeFilter("attendanceStatus", event.target.value)
            }
            options={STATUS_OPTIONS}
            placeholder="전체 수검 상태"
          />
          <Select
            aria-label="검수 상태 필터"
            value={filters.reviewStatus}
            onChange={(event) =>
              changeFilter("reviewStatus", event.target.value)
            }
            options={REVIEW_OPTIONS}
            placeholder="전체 검수 상태"
          />
        </Filters>
        {loadState === "loading" && <Skeleton height="14rem" />}
        {loadState === "error" && (
          <ErrorState
            title="검진 대상 목록을 불러오지 못했습니다."
            description={errorMessage}
            onRetry={refresh}
          />
        )}
        {loadState === "success" &&
          (result.items.length === 0 ? (
            <EmptyState
              title="검진 대상이 없습니다."
              description="올해 대상 지정을 눌러 재직 임직원을 정기검진 대상으로 추가하세요."
            />
          ) : (
            <DataTable
              label="정기검진 대상 목록"
              columns={columns}
              rows={result.items}
              getRowKey={(item) => item.assignmentId}
            />
          ))}
        {loadState === "success" && (
          <Pagination
            page={page + 1}
            totalPages={result.totalPages}
            onPageChange={(nextPage) => {
              setLoadState("loading");
              setPage(nextPage - 1);
            }}
          />
        )}
      </Card>
    </>
  );
}
