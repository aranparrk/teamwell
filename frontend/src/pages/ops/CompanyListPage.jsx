import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";
import styled from "styled-components";
import { Plus } from "lucide-react";
import { getErrorMessage } from "../../api/errorMessage";
import { getCompanies, resendInvitation } from "../../api/opsCompanyApi";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import StatusBadge from "../../components/display/StatusBadge";
import ErrorState from "../../components/feedback/ErrorState";
import Spinner from "../../components/feedback/Spinner";
import Toast from "../../components/feedback/Toast";
import Button from "../../components/form/Button";
import SearchInput from "../../components/form/SearchInput";
import Select from "../../components/form/Select";
import PageHeader from "../../components/layout/PageHeader";
import Pagination from "../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";
import CompanyDetailModal from "./CompanyDetailModal";
import {
  COMPANY_STATUS_OPTIONS,
  INVITE_STATUS_OPTIONS,
  formatRegisteredDate,
  getSignupBadge,
} from "./companyLabels";

const PAGE_SIZE = 10;
const SEARCH_DELAY_MS = 300;
const TOAST_DURATION_MS = 5000;
const INITIAL_CONDITION = {
  keyword: "",
  status: "ALL",
  inviteStatus: "ALL",
  page: 0,
};

const Stack = styled.div`
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: var(--space-lg);
`;

const Toolbar = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
`;

const SearchBox = styled.div`
  width: min(100%, 24rem);
`;

const FilterBox = styled.div`
  width: max-content;
  max-width: 100%;
`;

const Count = styled.p`
  margin: 0 0 0 auto;
  color: var(--color-text-muted);
  white-space: nowrap;
`;

const StatusCell = styled.div`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
`;

const ClickableRows = styled.div`
  min-width: 0;

  tbody tr:has(button) {
    cursor: pointer;
  }

  tbody tr:has(button):hover {
    background: var(--color-surface-tint);
  }
`;

const NameButton = styled.button`
  padding: 0;
  border: 0;
  background: none;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
`;

function getRegistrationToast(registered) {
  if (!registered) {
    return null;
  }
  return registered.invitationFailed
    ? {
        tone: "warning",
        message: "기업은 등록됐지만 초대 메일 발송에 실패했습니다.",
      }
    : { tone: "success", message: "초대 메일이 발송되었습니다." };
}

/** 기업 목록과 검색·상태 필터, 상세 카드 열기, 발송 실패한 초대 다시 보내기(OPS-03-01, API-OPS-004·007). */
export default function CompanyListPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const title = "기업 관리";
  const breadcrumbs = usePageBreadcrumbs(title);
  const registered = location.state?.registered;
  const [toast, setToast] = useState(() => getRegistrationToast(registered));
  const [searchText, setSearchText] = useState("");
  const [condition, setCondition] = useState(INITIAL_CONDITION);
  const [list, setList] = useState({ status: "loading" });
  const [reloadCount, setReloadCount] = useState(0);
  const [resendingId, setResendingId] = useState(null);
  const [selectedId, setSelectedId] = useState(null);

  useEffect(() => {
    // 새로고침했을 때 같은 안내가 다시 나오지 않게 한 번 보여 준 값은 지운다.
    if (registered) {
      navigate(".", { replace: true, state: null });
    }
  }, [registered, navigate]);

  useEffect(() => {
    if (!toast) {
      return undefined;
    }
    const timer = setTimeout(() => setToast(null), TOAST_DURATION_MS);
    return () => clearTimeout(timer);
  }, [toast]);

  // 글자를 칠 때마다 서버를 부르지 않도록 잠깐 멈추면 검색한다.
  useEffect(() => {
    const timer = setTimeout(() => {
      const keyword = searchText.trim();
      setCondition((current) =>
        current.keyword === keyword
          ? current
          : { ...current, keyword, page: 0 },
      );
    }, SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [searchText]);

  useEffect(() => {
    let ignore = false;
    getCompanies({ ...condition, size: PAGE_SIZE })
      .then((data) => {
        if (ignore) return;
        // 다시 보내기로 마지막 쪽이 비면 남아 있는 마지막 쪽을 보여 준다.
        if (data.items.length === 0 && condition.page > 0) {
          const lastPage = Math.max(0, data.totalPages - 1);
          setCondition((current) => ({ ...current, page: lastPage }));
          return;
        }
        setList({ status: "ready", data });
      })
      .catch((error) => {
        if (!ignore) setList({ status: "error", error });
      });
    return () => {
      ignore = true;
    };
  }, [condition, reloadCount]);

  function changeCondition(changes) {
    setCondition((current) => ({ ...current, page: 0, ...changes }));
    setList({ status: "loading" });
  }

  function reload() {
    setReloadCount((count) => count + 1);
  }

  // 공통 표에는 행 클릭이 없어 바깥에서 받아 몇 번째 행인지 찾는다. 행 안의 버튼은 각자 처리한다.
  function handleRowClick(event) {
    const row = event.target.closest("tbody tr");
    if (!row || event.target.closest("button")) return;
    const company = list.data.items[row.sectionRowIndex];
    if (company) setSelectedId(company.companyId);
  }

  async function handleResend(companyId) {
    setResendingId(companyId);
    try {
      await resendInvitation(companyId);
      setToast({ tone: "success", message: "초대 메일이 발송되었습니다." });
    } catch (error) {
      setToast({ tone: "error", message: getErrorMessage(error) });
    } finally {
      setResendingId(null);
      // 실패해도 그사이 가입했거나 다른 운영자가 보냈을 수 있어 최신 상태를 다시 받는다.
      reload();
    }
  }

  const columns = [
    {
      key: "companyName",
      header: "기업명",
      render: ({ companyId, companyName }) => (
        <NameButton type="button" onClick={() => setSelectedId(companyId)}>
          {companyName}
        </NameButton>
      ),
    },
    {
      key: "companyCode",
      header: "기업코드",
      render: ({ companyCode }) => companyCode ?? "미발급",
    },
    {
      key: "firstAdminName",
      header: "최초 담당자",
      render: ({ firstAdminName }) => firstAdminName ?? "-",
    },
    {
      key: "createdAt",
      header: "등록일",
      render: ({ createdAt }) => formatRegisteredDate(createdAt),
    },
    {
      key: "signupStatus",
      header: "가입 상태",
      render: (company) => {
        const { label, tone } = getSignupBadge(company);
        return (
          <StatusCell>
            <StatusBadge tone={tone}>{label}</StatusBadge>
            {company.invitationStatus === "FAILED" && (
              <Button
                size="sm"
                variant="outline"
                aria-label={`${company.companyName} 초대 메일 다시 보내기`}
                onClick={() => handleResend(company.companyId)}
                loading={resendingId === company.companyId}
                disabled={resendingId !== null}
              >
                다시 보내기
              </Button>
            )}
          </StatusCell>
        );
      },
    },
  ];

  return (
    <>
      <PageHeader
        title={title}
        breadcrumbs={breadcrumbs}
        actions={
          <Button
            onClick={() => navigate("/ops/companies/new")}
            leftIcon={<Plus size={18} />}
          >
            기업 등록
          </Button>
        }
      />
      <Toast tone={toast?.tone} onDismiss={() => setToast(null)}>
        {toast?.message}
      </Toast>
      <Card title="등록 기업 목록">
        <Stack>
          <Toolbar>
            <SearchBox>
              <SearchInput
                aria-label="기업 검색"
                placeholder="기업명, 기업코드, 사업자등록번호 검색"
                value={searchText}
                onChange={(event) => setSearchText(event.target.value)}
              />
            </SearchBox>
            <FilterBox>
              <Select
                aria-label="가입 상태 필터"
                value={condition.status}
                onChange={(event) =>
                  changeCondition({
                    status: event.target.value,
                    inviteStatus: "ALL",
                  })
                }
                options={COMPANY_STATUS_OPTIONS}
              />
            </FilterBox>
            {condition.status === "INVITE_REQUIRED" && (
              <FilterBox>
                <Select
                  aria-label="초대 상태 필터"
                  value={condition.inviteStatus}
                  onChange={(event) =>
                    changeCondition({ inviteStatus: event.target.value })
                  }
                  options={INVITE_STATUS_OPTIONS}
                />
              </FilterBox>
            )}
            {list.status === "ready" && (
              <Count>
                총 <strong>{list.data.totalCount}</strong>개 기업
              </Count>
            )}
          </Toolbar>
          {list.status === "loading" && (
            <Spinner label="기업 목록을 불러오는 중입니다." />
          )}
          {list.status === "error" && (
            <ErrorState
              title="기업 목록을 불러오지 못했습니다."
              description={getErrorMessage(list.error)}
              onRetry={() => {
                setList({ status: "loading" });
                reload();
              }}
            />
          )}
          {list.status === "ready" && (
            <>
              <ClickableRows onClick={handleRowClick}>
                <DataTable
                  bleed
                  label="등록 기업 목록"
                  columns={columns}
                  rows={list.data.items}
                  getRowKey={({ companyId }) => companyId}
                  emptyMessage="조건에 맞는 기업이 없습니다."
                />
              </ClickableRows>
              <Pagination
                page={list.data.page + 1}
                totalPages={list.data.totalPages}
                onPageChange={(nextPage) =>
                  changeCondition({ page: nextPage - 1 })
                }
              />
            </>
          )}
        </Stack>
      </Card>
      {selectedId !== null && (
        <CompanyDetailModal
          key={selectedId}
          companyId={selectedId}
          onClose={() => setSelectedId(null)}
          onChanged={reload}
        />
      )}
    </>
  );
}
