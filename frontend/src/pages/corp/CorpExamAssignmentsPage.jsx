import { useCallback, useEffect, useState } from "react";
import styled from "styled-components";
import {
  assignRegularExamTargets,
  confirmExamAttendance,
  downloadCorpExamAssignments,
  getCorpExamAssignments,
  patchCorpExamAssignmentDueDates,
  patchExamAssignmentDueDate,
} from "../../api/examAssignmentApi";
import { getEmployees } from "../../api/employeeApi";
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
const EmployeeChoices = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr));
  gap: var(--space-sm) var(--space-lg);
  margin-block: var(--space-md);
`;
const EmployeeChoice = styled.label`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
`;
const STATUS_LABELS = {
  NOT_EXAMINED: "미수검",
  PENDING_CONFIRMATION: "확인 대기",
  COMPLETED: "수검 완료",
  EXCLUDED: "제외",
};
const REVIEW_LABELS = {
  NOT_SUBMITTED: "미제출",
  EXTRACTING: "분석 중",
  PENDING_REVIEW: "확인 대기",
  APPROVED: "승인",
  REJECTED: "반려",
};
const STATUS_OPTIONS = Object.entries(STATUS_LABELS).map(([value, label]) => ({
  value,
  label,
}));
const CONFIRMABLE_STATUS_OPTIONS = STATUS_OPTIONS.filter(
  ({ value }) => value !== "PENDING_CONFIRMATION",
);
const PENDING_CONFIRMATION_OPTION = {
  value: "PENDING_CONFIRMATION",
  label: STATUS_LABELS.PENDING_CONFIRMATION,
  disabled: true,
};
const REVIEW_OPTIONS = Object.entries(REVIEW_LABELS).map(([value, label]) => ({
  value,
  label,
}));

export default function CorpExamAssignmentsPage() {
  const breadcrumbs = usePageBreadcrumbs("검진 대상 관리", [
    { label: "기업 관리" },
  ]);
  const [filters, setFilters] = useState({
    keyword: "",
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
  const [examYear, setExamYear] = useState(CURRENT_YEAR);
  const [dueOn, setDueOn] = useState("");
  const [employees, setEmployees] = useState([]);
  const [employeePage, setEmployeePage] = useState(0);
  const [employeeTotalPages, setEmployeeTotalPages] = useState(0);
  const [selectedEmployeeIds, setSelectedEmployeeIds] = useState(
    () => new Set(),
  );
  const [employeeLoadState, setEmployeeLoadState] = useState("loading");
  const [employeeReload, setEmployeeReload] = useState(0);
  const [excludedAssignmentIds, setExcludedAssignmentIds] = useState(
    () => new Set(),
  );
  const [bulkDueDateConfirmOpen, setBulkDueDateConfirmOpen] = useState(false);

  const refresh = useCallback(() => {
    setLoadState("loading");
    setReload((count) => count + 1);
  }, []);
  useEffect(() => {
    let active = true;
    getCorpExamAssignments({
      ...filters,
      examYear: Number(examYear),
      page,
      size: 20,
    })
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
  }, [filters, examYear, page, reload]);

  useEffect(() => {
    let active = true;
    getEmployees({ employmentStatus: "ACTIVE", page: employeePage, size: 100 })
      .then((data) => {
        if (active) {
          setEmployees(data.items);
          setEmployeeTotalPages(data.totalPages);
          setEmployeeLoadState("success");
        }
      })
      .catch((error) => {
        if (active) {
          setErrorMessage(getErrorMessage(error));
          setEmployeeLoadState("error");
        }
      });
    return () => {
      active = false;
    };
  }, [employeePage, employeeReload]);

  function changeFilter(name, value) {
    setLoadState("loading");
    setFilters((current) => ({ ...current, [name]: value }));
    setPage(0);
  }

  function changeExamYear(value) {
    setLoadState("loading");
    setExamYear(value);
    setPage(0);
    setExcludedAssignmentIds(new Set());
  }

  async function assignTargets() {
    setWorking(true);
    setNotice("");
    try {
      const response = await assignRegularExamTargets({
        examYear: Number(examYear),
        dueOn,
        employeeIds: [...selectedEmployeeIds],
      });
      setNotice(
        `${response.examYear}년 정기검진 대상 ${response.createdCount}명을 추가했습니다. 이미 지정된 ${response.skippedCount}명은 건너뛰었습니다.`,
      );
      setSelectedEmployeeIds(new Set());
      refresh();
    } catch (error) {
      setNotice(getErrorMessage(error));
    } finally {
      setWorking(false);
    }
  }

  function toggleEmployee(employeeId) {
    setSelectedEmployeeIds((current) => {
      const next = new Set(current);
      if (next.has(employeeId)) next.delete(employeeId);
      else next.add(employeeId);
      return next;
    });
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

  async function updateAttendanceStatus(assignmentId, attendanceStatus) {
    setWorking(true);
    setNotice("");
    try {
      await confirmExamAttendance(assignmentId, attendanceStatus);
      setNotice("수검 상태를 확정했습니다.");
      refresh();
    } catch (error) {
      setNotice(getErrorMessage(error));
    } finally {
      setWorking(false);
    }
  }

  async function downloadFilteredAssignments() {
    setNotice("");
    try {
      const blob = await downloadCorpExamAssignments({
        ...filters,
        examYear: Number(examYear),
      });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `teamwell-exam-status-${examYear}.xlsx`;
      document.body.append(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
      setNotice("검진 현황 엑셀을 다운로드했습니다.");
    } catch (error) {
      setNotice(getErrorMessage(error));
    }
  }

  async function updateCommonDueDate() {
    setWorking(true);
    setNotice("");
    try {
      await patchCorpExamAssignmentDueDates({
        examYear: Number(examYear),
        dueOn,
        excludeAssignmentIds: [...excludedAssignmentIds],
      });
      setNotice(`${examYear}년 정기검진 대상의 공통 마감일을 변경했습니다.`);
      setExcludedAssignmentIds(new Set());
      setBulkDueDateConfirmOpen(false);
      refresh();
    } catch (error) {
      setNotice(getErrorMessage(error));
      setBulkDueDateConfirmOpen(false);
    } finally {
      setWorking(false);
    }
  }

  function toggleExcludedAssignment(assignmentId) {
    setExcludedAssignmentIds((current) => {
      const next = new Set(current);
      if (next.has(assignmentId)) next.delete(assignmentId);
      else next.add(assignmentId);
      return next;
    });
  }

  const columns = [
    {
      key: "excludeFromBulkDueDate",
      header: "일괄 변경 제외",
      render: (item) => (
        <input
          type="checkbox"
          aria-label={`${item.employeeName} 일괄 마감일 변경에서 제외`}
          checked={excludedAssignmentIds.has(item.assignmentId)}
          onChange={() => toggleExcludedAssignment(item.assignmentId)}
        />
      ),
    },
    { key: "employeeNo", header: "사번" },
    { key: "employeeName", header: "이름" },
    {
      key: "reportedExamOn",
      header: "신고 검진일",
      render: (item) => item.reportedExamOn ?? "-",
    },
    { key: "department", header: "부서" },
    { key: "jobTitle", header: "직급" },
    {
      key: "attendanceStatus",
      header: "수검 상태",
      render: (item) => (
        <Select
          aria-label={`${item.employeeName} 수검 상태`}
          value={item.attendanceStatus}
          options={
            item.attendanceStatus === "PENDING_CONFIRMATION"
              ? [PENDING_CONFIRMATION_OPTION, ...CONFIRMABLE_STATUS_OPTIONS]
              : CONFIRMABLE_STATUS_OPTIONS
          }
          style={{ minWidth: "10rem" }}
          disabled={working}
          onChange={(event) =>
            updateAttendanceStatus(item.assignmentId, event.target.value)
          }
        />
      ),
    },
    {
      key: "completedAt",
      header: "확정 시각",
      render: (item) =>
        item.completedAt
          ? new Date(item.completedAt).toLocaleString("ko-KR", {
              timeZone: "Asia/Seoul",
            })
          : "-",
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
            aria-label={`${item.employeeName} 마감일`}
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
        description="선택한 연도의 정기검진 대상을 지정하고 직원별 수검 현황과 마감일을 관리합니다."
        breadcrumbs={breadcrumbs}
        actions={
          <>
            <Button variant="secondary" onClick={downloadFilteredAssignments}>
              엑셀 다운로드
            </Button>
            <Button
              onClick={assignTargets}
              disabled={working || selectedEmployeeIds.size === 0 || !dueOn}
            >
              {working ? "처리 중…" : "선택 대상 지정"}
            </Button>
          </>
        }
      />
      {notice && <Alert>{notice}</Alert>}
      <Card title="정기검진 대상 지정">
        <Filters>
          <Input
            aria-label="검진 연도"
            type="number"
            min="2000"
            value={examYear}
            onChange={(event) => changeExamYear(event.target.value)}
          />
          <Input
            aria-label="공통 마감일"
            type="date"
            value={dueOn}
            onChange={(event) => setDueOn(event.target.value)}
          />
        </Filters>
        {employeeLoadState === "loading" && <Skeleton height="6rem" />}
        {employeeLoadState === "error" && (
          <ErrorState
            title="재직 임직원 목록을 불러오지 못했습니다."
            description={errorMessage}
            onRetry={() => {
              setEmployeeLoadState("loading");
              setEmployeeReload((current) => current + 1);
            }}
          />
        )}
        {employeeLoadState === "success" && employees.length === 0 && (
          <EmptyState title="선택할 재직 임직원이 없습니다." />
        )}
        {employeeLoadState === "success" && employees.length > 0 && (
          <>
            <EmployeeChoices>
              {employees.map((employee) => (
                <EmployeeChoice key={employee.employeeId}>
                  <input
                    type="checkbox"
                    checked={selectedEmployeeIds.has(employee.employeeId)}
                    onChange={() => toggleEmployee(employee.employeeId)}
                  />
                  {employee.name} ({employee.employeeNo})
                </EmployeeChoice>
              ))}
            </EmployeeChoices>
            <Pagination
              page={employeePage + 1}
              totalPages={employeeTotalPages}
              onPageChange={(nextPage) => {
                setEmployeeLoadState("loading");
                setEmployeePage(nextPage - 1);
              }}
            />
          </>
        )}
        <p>
          선택한 임직원 {selectedEmployeeIds.size}명에게 정기검진 대상을
          지정합니다.
        </p>
      </Card>
      <Card title="정기검진 대상">
        <Filters>
          <p>
            공통 마감일 {dueOn || "미선택"} · 일괄 변경에서 제외할 대상{" "}
            {excludedAssignmentIds.size}명
          </p>
          <Button
            variant="secondary"
            disabled={working || !dueOn}
            onClick={() => setBulkDueDateConfirmOpen(true)}
          >
            공통 마감일 일괄 변경
          </Button>
        </Filters>
        <p>
          일괄 변경은 현재 목록 필터와 관계없이 해당 연도의 재직 임직원 정기검진
          대상 전체에 적용됩니다.
        </p>
        <Filters>
          <Input
            aria-label="이름 또는 사번 검색"
            placeholder="이름 또는 사번"
            value={filters.keyword}
            onChange={(event) => changeFilter("keyword", event.target.value)}
          />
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
      <ConfirmDialog
        open={bulkDueDateConfirmOpen}
        title="공통 마감일을 변경할까요?"
        onCancel={() => setBulkDueDateConfirmOpen(false)}
        onConfirm={updateCommonDueDate}
        confirmLabel="변경"
        cancelLabel="취소"
        loading={working}
      >
        {examYear}년 정기검진 대상의 마감일을 {dueOn}로 변경합니다. 현재 목록
        필터와 관계없이 해당 연도 전체 대상에 적용되며, 제외한{" "}
        {excludedAssignmentIds.size}명은 그대로 둡니다.
      </ConfirmDialog>
    </>
  );
}
