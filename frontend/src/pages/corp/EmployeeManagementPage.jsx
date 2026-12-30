import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router";
import styled from "styled-components";
import {
  createEmployee,
  getEmployee,
  getEmployees,
  patchEmployee,
  resignEmployee,
} from "../../api/employeeApi";
import { getErrorMessage, getFieldErrors } from "../../api/errorMessage";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import StatusBadge from "../../components/display/StatusBadge";
import Alert from "../../components/feedback/Alert";
import EmptyState from "../../components/feedback/EmptyState";
import ErrorState from "../../components/feedback/ErrorState";
import Skeleton from "../../components/feedback/Skeleton";
import Button from "../../components/form/Button";
import FormField from "../../components/form/FormField";
import Input from "../../components/form/Input";
import SearchInput from "../../components/form/SearchInput";
import Select from "../../components/form/Select";
import PageHeader from "../../components/layout/PageHeader";
import Pagination from "../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const SECTIONS = [
  { name: "employeeNo", label: "사번", type: "text", example: "E0001" },
  { name: "name", label: "이름", type: "text", example: "홍길동" },
  { name: "birthDate", label: "생년월일", type: "date" },
  { name: "gender", label: "성별", type: "select" },
  {
    name: "workEmail",
    label: "사내메일",
    type: "email",
    example: "employee@teamwell.test",
  },
  { name: "department", label: "부서", type: "text", example: "인사팀" },
  { name: "jobTitle", label: "직급", type: "text", example: "대리" },
  { name: "joinedOn", label: "입사일", type: "date" },
  {
    name: "phoneNumber",
    label: "전화번호",
    type: "tel",
    example: "010-1234-5678",
  },
];

const EMPTY_PROFILE = Object.fromEntries(
  SECTIONS.map(({ name }) => [name, ""]),
);

const PageStack = styled.div`
  display: grid;
  gap: var(--space-lg);
  min-width: 0;
`;

const Filters = styled.div`
  display: grid;
  grid-template-columns: minmax(14rem, 1fr) minmax(9rem, 12rem);
  gap: var(--space-md);
  align-items: end;

  @media (max-width: 40rem) {
    grid-template-columns: 1fr;
  }
`;

const ResultText = styled.p`
  margin-block-end: var(--space-md);
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
`;

const FormGrid = styled.div`
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-lg) var(--space-xl);

  @media (max-width: 42rem) {
    grid-template-columns: 1fr;
  }
`;

const FormActions = styled.div`
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-sm);
  margin-block-start: var(--space-xl);
`;

const DetailGrid = styled.dl`
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 var(--space-xl);
  margin: 0;

  @media (max-width: 42rem) {
    grid-template-columns: 1fr;
  }
`;

const DetailItem = styled.div`
  display: grid;
  grid-template-columns: minmax(7rem, 0.8fr) minmax(0, 1.2fr);
  gap: var(--space-md);
  padding-block: var(--space-md);
  border-block-end: 1px solid var(--color-panel-line);

  dt {
    color: var(--color-text-muted);
    font-size: var(--font-size-caption);
  }

  dd {
    min-width: 0;
    margin: 0;
    color: var(--color-text-strong);
    overflow-wrap: anywhere;
  }
`;

const ActionGroup = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
`;

function displayDate(value) {
  return value || "-";
}

function employeeStatus(status) {
  return status === "ACTIVE" ? (
    <StatusBadge tone="success">재직</StatusBadge>
  ) : (
    <StatusBadge tone="neutral">퇴사</StatusBadge>
  );
}

function attendanceStatusLabel(status) {
  return ({
    NOT_EXAMINED: "미수검",
    PENDING_CONFIRMATION: "확인 대기",
    COMPLETED: "수검 완료",
    EXCLUDED: "제외",
  })[status] ?? "-";
}

function FormControl({
  id,
  field,
  value,
  onChange,
  error,
  required,
  "aria-describedby": describedBy,
}) {
  if (field.type === "select") {
    return (
      <Select
        id={id}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        error={Boolean(error)}
        required={required}
        aria-describedby={describedBy}
        options={[
          { value: "MALE", label: "남성" },
          { value: "FEMALE", label: "여성" },
        ]}
        placeholder="성별을 선택해 주세요"
      />
    );
  }

  return (
    <Input
      id={id}
      type={field.type}
      value={value}
      onChange={(event) => onChange(event.target.value)}
      placeholder={field.example}
      maxLength={
        field.name === "employeeNo"
          ? 50
          : field.name === "workEmail"
            ? 254
            : 100
      }
      required={required}
      error={Boolean(error)}
      aria-describedby={describedBy}
    />
  );
}

function EmployeeProfileForm({ initialEmployee, mode, onCancel, onSaved }) {
  const [values, setValues] = useState(() => ({
    ...EMPTY_PROFILE,
    ...(initialEmployee ?? {}),
  }));
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMessage, setErrorMessage] = useState("");
  const [saving, setSaving] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setSaving(true);
    setErrorMessage("");
    setFieldErrors({});
    try {
      if (mode === "create") {
        await createEmployee(values);
      } else {
        const changes = Object.fromEntries(
          SECTIONS.filter(
            ({ name }) => values[name] !== (initialEmployee?.[name] ?? ""),
          ).map(({ name }) => [name, values[name]]),
        );
        if (Object.keys(changes).length === 0) {
          setErrorMessage("변경된 항목이 없습니다.");
          return;
        }
        await patchEmployee(initialEmployee.employeeId, changes);
      }
      onSaved();
    } catch (error) {
      setErrorMessage(getErrorMessage(error));
      setFieldErrors(getFieldErrors(error));
    } finally {
      setSaving(false);
    }
  }

  return (
    <Card title={mode === "create" ? "임직원 개별 등록" : "임직원 정보 수정"}>
      <form onSubmit={handleSubmit}>
        {errorMessage && <Alert tone="error">{errorMessage}</Alert>}
        <FormGrid>
          {SECTIONS.map((field) => (
            <FormField
              key={field.name}
              label={field.label}
              required={mode === "create"}
              error={fieldErrors[field.name]}
              helperText={
                mode === "edit"
                  ? "필수 항목입니다. 수정하지 않는 칸은 기존 정보가 유지됩니다."
                  : undefined
              }
            >
              <FormControl
                field={field}
                value={values[field.name] ?? ""}
                onChange={(value) =>
                  setValues((current) => ({ ...current, [field.name]: value }))
                }
                error={fieldErrors[field.name]}
                required={mode === "create"}
              />
            </FormField>
          ))}
        </FormGrid>
        <FormActions>
          <Button
            type="button"
            variant="secondary"
            onClick={onCancel}
            disabled={saving}
          >
            취소
          </Button>
          <Button type="submit" loading={saving}>
            {mode === "create" ? "등록" : "변경 저장"}
          </Button>
        </FormActions>
      </form>
    </Card>
  );
}

function EmployeeList() {
  const navigate = useNavigate();
  const breadcrumbs = usePageBreadcrumbs("임직원 관리");
  const [keyword, setKeyword] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [attendanceFilter, setAttendanceFilter] = useState("");
  const [employees, setEmployees] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalCount, setTotalCount] = useState(0);
  const [loadState, setLoadState] = useState("loading");
  const [errorMessage, setErrorMessage] = useState("");
  const [reloadCount, setReloadCount] = useState(0);
  const [creating, setCreating] = useState(false);
  const [notice, setNotice] = useState("");

  function reloadEmployees() {
    setLoadState("loading");
    setReloadCount((count) => count + 1);
  }

  useEffect(() => {
    let active = true;
    getEmployees({ keyword: keyword.trim(), employmentStatus: statusFilter,
      attendanceStatus: attendanceFilter, page, size: 10 })
      .then((result) => {
        if (!active) return;
        setEmployees(result.items);
        setPage(result.page);
        setTotalPages(result.totalPages);
        setTotalCount(result.totalCount);
        setLoadState("success");
      })
      .catch((error) => {
        if (!active) return;
        setErrorMessage(getErrorMessage(error));
        setLoadState("error");
      });
    return () => {
      active = false;
    };
  }, [keyword, statusFilter, attendanceFilter, page, reloadCount]);

  const columns = [
    { key: "name", header: "이름" },
    { key: "employeeNo", header: "사번" },
    {
      key: "birthDate",
      header: "생년월일",
      render: ({ birthDate }) => displayDate(birthDate),
    },
    {
      key: "gender",
      header: "성별",
      render: ({ gender }) =>
        gender === "FEMALE" ? "여성" : gender === "MALE" ? "남성" : "-",
    },
    { key: "department", header: "부서" },
    { key: "jobTitle", header: "직급" },
    { key: "workEmail", header: "사내메일" },
    { key: "phoneNumber", header: "전화번호" },
    {
      key: "joinedOn",
      header: "입사일",
      render: ({ joinedOn }) => displayDate(joinedOn),
    },
    {
      key: "attendanceStatus",
      header: "수검 상태",
      render: ({ attendanceStatus }) => attendanceStatusLabel(attendanceStatus),
    },
    {
      key: "employmentStatus",
      header: "재직 상태",
      render: ({ employmentStatus: status }) => employeeStatus(status),
    },
    {
      key: "registered",
      header: "가입 여부",
      render: ({ registered }) => (
        <StatusBadge tone={registered ? "success" : "warning"}>
          {registered ? "가입 완료" : "미가입"}
        </StatusBadge>
      ),
    },
    {
      key: "detail",
      header: "상세",
      render: (employee) => (
        <Button
          variant="outline"
          size="sm"
          onClick={() => navigate(`/corp/employees/${employee.employeeId}`)}
          aria-label={`${employee.name} 상세 보기`}
        >
          상세
        </Button>
      ),
    },
  ];

  return (
    <PageStack>
      <PageHeader
        title="임직원 관리"
        description="기업 소속 임직원 정보를 등록하고 확인합니다."
        breadcrumbs={breadcrumbs}
        actions={
          <>
            <Button
              variant="outline"
              onClick={() => navigate("/corp/employees/upload")}
            >
              엑셀 일괄 등록
            </Button>
            <Button
              onClick={() => {
                setCreating((current) => !current);
                setNotice("");
              }}
            >
              {creating ? "등록 닫기" : "임직원 등록"}
            </Button>
          </>
        }
      />

      {notice && <Alert tone="success">{notice}</Alert>}
      {creating && (
        <EmployeeProfileForm
          mode="create"
          onCancel={() => setCreating(false)}
          onSaved={() => {
            setCreating(false);
            setNotice("임직원을 등록했습니다.");
            reloadEmployees();
          }}
        />
      )}

      <Card title="임직원 명단">
        <Filters>
          <SearchInput
            aria-label="이름 또는 사번 검색"
            placeholder="이름 또는 사번 검색"
            value={keyword}
            onChange={(event) => {
              setLoadState("loading");
              setKeyword(event.target.value);
              setPage(0);
            }}
          />
          <Select
            aria-label="재직 상태 필터"
            value={statusFilter}
            onChange={(event) => {
              setLoadState("loading");
              setStatusFilter(event.target.value);
              setPage(0);
            }}
            options={[
              { value: "ACTIVE", label: "재직" },
              { value: "RESIGNED", label: "퇴사" },
            ]}
            placeholder="전체 상태"
          />
          <Select
            aria-label="수검 상태 필터"
            value={attendanceFilter}
            onChange={(event) => {
              setLoadState("loading");
              setAttendanceFilter(event.target.value);
              setPage(0);
            }}
            options={[
              { value: "NOT_EXAMINED", label: "미수검" },
              { value: "PENDING_CONFIRMATION", label: "확인 대기" },
              { value: "COMPLETED", label: "수검 완료" },
              { value: "EXCLUDED", label: "제외" },
            ]}
            placeholder="전체 수검 상태"
          />
        </Filters>
        <ResultText aria-live="polite">
          {loadState === "success" ? `${totalCount}명` : "임직원 명단"}
        </ResultText>
        {loadState === "loading" && <Skeleton height="12rem" />}
        {loadState === "error" && (
          <ErrorState
            title="임직원 명단을 불러오지 못했어요."
            description={errorMessage}
            onRetry={reloadEmployees}
          />
        )}
        {loadState === "success" &&
          (employees.length === 0 ? (
            <EmptyState
              title="등록된 임직원이 없어요."
              description="검색 조건을 바꾸거나 임직원을 등록해 주세요."
              action={
                <Button onClick={() => setCreating(true)}>임직원 등록</Button>
              }
            />
          ) : (
            <DataTable
              label="임직원 명단"
              columns={columns}
              rows={employees}
              getRowKey={(employee) => employee.employeeId}
              emptyMessage="등록된 임직원이 없어요."
            />
          ))}
        {loadState === "success" && <Pagination page={page + 1} totalPages={totalPages}
          onPageChange={(nextPage) => { setLoadState("loading"); setPage(nextPage - 1); }} />}
      </Card>
    </PageStack>
  );
}

function EmployeeDetail({ employeeId }) {
  const navigate = useNavigate();
  const breadcrumbs = usePageBreadcrumbs("임직원 상세", [
    { label: "임직원 관리" },
  ]);
  const [employee, setEmployee] = useState(null);
  const [loadState, setLoadState] = useState("loading");
  const [errorMessage, setErrorMessage] = useState("");
  const [editing, setEditing] = useState(false);
  const [reloadCount, setReloadCount] = useState(0);
  const [offboardingDate, setOffboardingDate] = useState(() =>
    new Date().toLocaleDateString("sv-SE"),
  );
  const [today] = useState(() => new Date().toLocaleDateString("sv-SE"));
  const [offboardingError, setOffboardingError] = useState("");
  const [offboardingLoading, setOffboardingLoading] = useState(false);

  function reloadEmployee() {
    setLoadState("loading");
    setReloadCount((count) => count + 1);
  }

  async function handleOffboarding() {
    setOffboardingError("");
    if (!offboardingDate) {
      setOffboardingError("퇴사일을 입력해 주세요.");
      return;
    }
    if (!window.confirm(`${employee.name}님의 ${offboardingDate} 퇴사를 처리할까요? 처리하면 현재 소속이 해제되고 로그인 세션이 종료됩니다.`)) {
      return;
    }
    setOffboardingLoading(true);
    try {
      await resignEmployee(employeeId, offboardingDate);
      reloadEmployee();
    } catch (error) {
      setOffboardingError(getErrorMessage(error));
    } finally {
      setOffboardingLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    getEmployee(employeeId)
      .then((result) => {
        if (!active) return;
        setEmployee(result);
        setLoadState("success");
      })
      .catch((error) => {
        if (!active) return;
        setErrorMessage(getErrorMessage(error));
        setLoadState("error");
      });
    return () => {
      active = false;
    };
  }, [employeeId, reloadCount]);

  return (
    <PageStack>
      <PageHeader
        title={employee?.name ?? "임직원 상세"}
        breadcrumbs={breadcrumbs}
        actions={
          <ActionGroup>
            <Button
              variant="secondary"
              onClick={() => navigate("/corp/employees")}
            >
              목록으로
            </Button>
            {employee && !editing && (
              <Button onClick={() => setEditing(true)}>정보 수정</Button>
            )}
            {employee?.employmentStatus === "ACTIVE" && !editing && (
              <Button variant="danger" onClick={handleOffboarding} loading={offboardingLoading}>
                퇴사 처리
              </Button>
            )}
          </ActionGroup>
        }
      />
      {loadState === "loading" && <Skeleton height="18rem" />}
      {loadState === "error" && (
        <Card>
          <ErrorState
            title="임직원 정보를 불러오지 못했어요."
            description={errorMessage}
            onRetry={reloadEmployee}
          />
        </Card>
      )}
      {loadState === "success" &&
        employee &&
        (editing ? (
          <EmployeeProfileForm
            key={employee.employeeId}
            mode="edit"
            initialEmployee={employee}
            onCancel={() => setEditing(false)}
            onSaved={() => {
              setEditing(false);
              reloadEmployee();
            }}
          />
        ) : (
          <Card title="임직원 정보">
            {employee.employmentStatus === "ACTIVE" && (
              <FormField label="퇴사일" htmlFor="offboarding-date" required error={offboardingError}>
                <Input
                  id="offboarding-date"
                  type="date"
                  max={today}
                  value={offboardingDate}
                  onChange={(event) => setOffboardingDate(event.target.value)}
                />
              </FormField>
            )}
            <DetailGrid>
              <DetailItem>
                <dt>이름</dt>
                <dd>{employee.name}</dd>
              </DetailItem>
              <DetailItem>
                <dt>사번</dt>
                <dd>{employee.employeeNo}</dd>
              </DetailItem>
              <DetailItem>
                <dt>생년월일</dt>
                <dd>{displayDate(employee.birthDate)}</dd>
              </DetailItem>
              <DetailItem>
                <dt>성별</dt>
                <dd>
                  {employee.gender === "FEMALE"
                    ? "여성"
                    : employee.gender === "MALE"
                      ? "남성"
                      : "-"}
                </dd>
              </DetailItem>
              <DetailItem>
                <dt>사내메일</dt>
                <dd>{employee.workEmail}</dd>
              </DetailItem>
              <DetailItem>
                <dt>부서</dt>
                <dd>{employee.department}</dd>
              </DetailItem>
              <DetailItem>
                <dt>직급</dt>
                <dd>{employee.jobTitle}</dd>
              </DetailItem>
              <DetailItem>
                <dt>입사일</dt>
                <dd>{displayDate(employee.joinedOn)}</dd>
              </DetailItem>
              <DetailItem>
                <dt>전화번호</dt>
                <dd>{employee.phoneNumber}</dd>
              </DetailItem>
              <DetailItem>
                <dt>재직 상태</dt>
                <dd>{employeeStatus(employee.employmentStatus)}</dd>
              </DetailItem>
              <DetailItem>
                <dt>수검 상태</dt>
                <dd>{attendanceStatusLabel(employee.attendanceStatus)}</dd>
              </DetailItem>
              <DetailItem>
                <dt>가입 여부</dt>
                <dd>{employee.registered ? "가입 완료" : "미가입"}</dd>
              </DetailItem>
              <DetailItem>
                <dt>계정 ID</dt>
                <dd>{employee.accountId ?? "-"}</dd>
              </DetailItem>
              <DetailItem>
                <dt>권한</dt>
                <dd>{employee.role ?? "-"}</dd>
              </DetailItem>
            </DetailGrid>
          </Card>
        ))}
    </PageStack>
  );
}

export default function EmployeeManagementPage() {
  const { employeeId } = useParams();
  return employeeId ? (
    <EmployeeDetail key={employeeId} employeeId={employeeId} />
  ) : (
    <EmployeeList />
  );
}
