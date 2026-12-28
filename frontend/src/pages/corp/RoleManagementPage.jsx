import { useEffect, useState } from "react";
import styled from "styled-components";
import { changeAccountRole } from "../../api/accountApi";
import { getEmployees } from "../../api/employeeApi";
import { getErrorMessage } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import Alert from "../../components/feedback/Alert";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Select from "../../components/form/Select";
import PageHeader from "../../components/layout/PageHeader";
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

export default function RoleManagementPage() {
  const breadcrumbs = usePageBreadcrumbs("권한 관리", [{ label: "기업 관리" }]);
  const [employees, setEmployees] = useState([]);
  const [status, setStatus] = useState("loading");
  const [message, setMessage] = useState("");
  const [notice, setNotice] = useState("");
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let active = true;
    getEmployees({ page: 0, size: 100, employmentStatus: "ACTIVE" })
      .then(
        (result) =>
          active && (setEmployees(result.items), setStatus("success")),
      )
      .catch(
        (error) =>
          active && (setMessage(getErrorMessage(error)), setStatus("error")),
      );
    return () => {
      active = false;
    };
  }, [retry]);

  async function updateRole(employee, role) {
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
              onChange={(event) => updateRole(employee, event.target.value)}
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
          <DataTable
            label="임직원 권한 목록"
            columns={columns}
            rows={employees}
            getRowKey={(employee) => employee.employeeId}
            emptyMessage="재직 임직원이 없습니다."
          />
        )}
      </Card>
    </>
  );
}
