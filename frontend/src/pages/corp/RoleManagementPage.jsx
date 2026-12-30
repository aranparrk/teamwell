import { useEffect, useState } from "react";
import styled from "styled-components";
import { changeAccountRole, transferCompanyAdmin } from "../../api/accountApi";
import { getEmployees } from "../../api/employeeApi";
import { getErrorMessage } from "../../api/errorMessage";
import { useAuth } from "../../auth/AuthContext";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import Alert from "../../components/feedback/Alert";
import ConfirmDialog from "../../components/feedback/ConfirmDialog";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import Select from "../../components/form/Select";
import PageHeader from "../../components/layout/PageHeader";
import Pagination from "../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const RoleCell = styled.div`
  display: grid;
  gap: var(--space-xs);
  min-width: 12rem;
`;
const ROLE_OPTIONS = [
  { value: "EMPLOYEE", label: "임직원" },
  { value: "HEALTH_MANAGER", label: "보건 담당자" },
  { value: "COMPANY_ADMIN", label: "인사 담당자" },
];
const ROLE_CHANGE_TO_LABEL = {
  EMPLOYEE: "임직원으로",
  HEALTH_MANAGER: "보건 담당자로",
  COMPANY_ADMIN: "인사 담당자로",
};

export default function RoleManagementPage() {
  const { account, signOut } = useAuth();
  const breadcrumbs = usePageBreadcrumbs("권한 관리", [{ label: "기업 관리" }]);
  const [employees, setEmployees] = useState([]);
  const [status, setStatus] = useState("loading");
  const [message, setMessage] = useState("");
  const [notice, setNotice] = useState("");
  const [retry, setRetry] = useState(0);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [pendingChange, setPendingChange] = useState(null);
  const [successorAccountId, setSuccessorAccountId] = useState("");
  const [pendingTransfer, setPendingTransfer] = useState(null);
  const [transferLoading, setTransferLoading] = useState(false);

  const transferCandidates = employees.filter(
    (employee) =>
      employee.accountId &&
      employee.accountId !== account?.accountId &&
      employee.role === "EMPLOYEE",
  );

  useEffect(() => {
    let active = true;
    getEmployees({ page, size: 20, employmentStatus: "ACTIVE" })
      .then(
        (result) => {
          if (!active) return;
          setEmployees(result.items);
          setTotalPages(result.totalPages ?? 1);
          setStatus("success");
        },
      )
      .catch(
        (error) =>
          active && (setMessage(getErrorMessage(error)), setStatus("error")),
      );
    return () => {
      active = false;
    };
  }, [page, retry]);

  async function updateRole() {
    const { employee, role } = pendingChange;
    setNotice("");
    try {
      await changeAccountRole(employee.accountId, role);
      setEmployees((items) =>
        items.map((item) =>
          item.employeeId === employee.employeeId ? { ...item, role } : item,
        ),
      );
      setNotice(
        `${employee.name}님의 권한을 변경했습니다. 해당 계정은 다시 로그인해야 합니다.`,
      );
    } catch (error) {
      setNotice(getErrorMessage(error));
    } finally {
      setPendingChange(null);
    }
  }

  async function transferAdmin() {
    if (!pendingTransfer) return;
    setTransferLoading(true);
    setNotice("");
    try {
      await transferCompanyAdmin(pendingTransfer.accountId);
      setPendingTransfer(null);
      await signOut();
    } catch (error) {
      setNotice(getErrorMessage(error));
      setPendingTransfer(null);
    } finally {
      setTransferLoading(false);
    }
  }

  const columns = [
    { key: "employeeNo", header: "사번" },
    { key: "name", header: "이름" },
    { key: "department", header: "부서" },
    {
      key: "role",
      header: "권한",
      render: (employee) =>
        employee.accountId ? (
          <RoleCell>
            <Select
              aria-label={`${employee.name} 권한`}
              value={employee.role ?? "EMPLOYEE"}
              onChange={(event) => {
                const role = event.target.value;
                if (role !== (employee.role ?? "EMPLOYEE")) {
                  setPendingChange({ employee, role });
                }
              }}
              options={ROLE_OPTIONS}
            />
          </RoleCell>
        ) : (
          "가입 전"
        ),
    },
  ];

  return (
    <>
      <PageHeader
        title="권한 관리"
        description="가입한 임직원의 역할을 변경합니다. 변경된 계정은 다시 로그인해야 적용됩니다."
        breadcrumbs={breadcrumbs}
      />
      {notice && <Alert>{notice}</Alert>}
      <Card title="임직원 권한">
        {status === "loading" && <Skeleton height="12rem" />}
        {status === "error" && (
          <ErrorState
            title="임직원 목록을 불러오지 못했습니다."
            description={message}
            onRetry={() => {
              setStatus("loading");
              setRetry((value) => value + 1);
            }}
          />
        )}
        {status === "success" && (
          <>
            <DataTable
              label="임직원 권한 목록"
              columns={columns}
              rows={employees}
              getRowKey={(employee) => employee.employeeId}
              emptyMessage="재직 임직원이 없습니다."
            />
            <Pagination
              page={page + 1}
              totalPages={totalPages}
              onPageChange={(nextPage) => {
                setSuccessorAccountId("");
                setPage(nextPage - 1);
              }}
              label="임직원 권한 목록 페이지 이동"
            />
          </>
        )}
      </Card>
      <Card title="인사 담당자 권한 이관">
        <p>
          마지막 인사 담당자는 같은 기업의 일반 임직원에게 권한을 넘길 수 있습니다.
          이관하면 현재 계정과 후임자 계정이 모두 다시 로그인해야 합니다.
        </p>
        <RoleCell>
          <Select
            aria-label="후임 인사 담당자"
            value={successorAccountId}
            onChange={(event) => setSuccessorAccountId(event.target.value)}
            placeholder="현재 목록 페이지에서 후임자를 선택하세요"
            options={transferCandidates.map((employee) => ({
              value: String(employee.accountId),
              label: `${employee.name} · ${employee.employeeNo}`,
            }))}
          />
          <Button
            variant="danger"
            disabled={!successorAccountId || transferLoading}
            loading={transferLoading}
            onClick={() => {
              const successor = transferCandidates.find(
                (employee) => String(employee.accountId) === successorAccountId,
              );
              if (successor) setPendingTransfer(successor);
            }}
          >
            권한 이관
          </Button>
        </RoleCell>
      </Card>
      <ConfirmDialog
        open={Boolean(pendingChange)}
        title="권한 변경 확인"
        onCancel={() => setPendingChange(null)}
        onConfirm={updateRole}
        confirmLabel="변경"
        cancelLabel="취소"
      >
        {pendingChange && (
          <p>
            {pendingChange.employee.name}님의 권한을{" "}
            {ROLE_OPTIONS.find(
              (option) => option.value === (pendingChange.employee.role ?? "EMPLOYEE"),
            )?.label ?? "임직원"}
            에서{" "}
            {ROLE_CHANGE_TO_LABEL[pendingChange.role] ?? "임직원으로"}{" "}
            변경할까요? 변경하면 {pendingChange.employee.name}님은 다시 로그인해야
            합니다.
          </p>
        )}
      </ConfirmDialog>
      <ConfirmDialog
        open={Boolean(pendingTransfer)}
        title="인사 담당자 권한 이관 확인"
        onCancel={() => setPendingTransfer(null)}
        onConfirm={transferAdmin}
        confirmLabel="이관 및 로그아웃"
        cancelLabel="취소"
        variant="danger"
        loading={transferLoading}
      >
        {pendingTransfer && (
          <p>
            {pendingTransfer.name}님에게 인사 담당자 권한을 넘기고 본인 권한을
            내려놓을까요? 이관 후 두 계정은 모두 다시 로그인해야 합니다.
          </p>
        )}
      </ConfirmDialog>
    </>
  );
}
