import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";
import styled from "styled-components";
import { Plus, Search } from "lucide-react";
import { getErrorMessage } from "../../api/errorMessage";
import { resendInvitation } from "../../api/opsCompanyApi";
import Button from "../../components/form/Button";
import Input from "../../components/form/Input";
import Card from "../../components/display/Card";
import Alert from "../../components/feedback/Alert";
import Toast from "../../components/feedback/Toast";
import PageHeader from "../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../routes/usePageBreadcrumbs";

const TOAST_DURATION_MS = 5000;

const FailedNotice = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
`;

const ListCard = styled(Card)`
  padding: 0;
  overflow: hidden;
  & > div:first-child {
    padding: var(--space-lg);
    margin: 0;
  }
`;

const ListTitle = styled.h2`
  padding: var(--space-lg) var(--space-lg) 0;
  color: var(--color-text-strong);
  font-size: var(--font-size-subtitle);
  font-weight: var(--font-weight-regular);
`;

const Toolbar = styled.div`
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-lg);
`;

const SearchBox = styled.label`
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  width: min(100%, 24rem);
  padding-inline: var(--space-md);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  background: var(--color-surface);
  & input {
    border: 0;
    padding-inline: 0;
  }
  & input:focus {
    box-shadow: none;
  }
`;

const StatusSelect = styled.select`
  min-height: var(--layout-input-height);
  padding: 0 var(--space-md);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  background: var(--color-surface);
  font: inherit;
`;

const Count = styled.p`
  margin: 0 0 0 auto;
  color: var(--color-text-muted);
  white-space: nowrap;
`;

const TableWrap = styled.div`
  overflow-x: auto;
  border-top: 1px solid var(--color-line);
`;

const Table = styled.table`
  width: 100%;
  border-collapse: collapse;
  text-align: left;
  th,
  td {
    padding: var(--space-md) var(--space-lg);
    border-bottom: 1px solid var(--color-line);
    white-space: nowrap;
  }
  th {
    color: var(--color-text-muted);
    background: var(--color-bg);
    font-weight: var(--font-weight-semibold);
  }
  td {
    color: var(--color-text);
  }
`;

const Empty = styled.p`
  margin: 0;
  padding: var(--space-2xl) var(--space-lg);
  color: var(--color-text-muted);
  text-align: center;
`;

const Loading = styled.p`
  margin: 0;
  padding: var(--space-2xl) var(--space-lg);
  color: var(--color-text-muted);
  text-align: center;
`;

export default function CompanyListPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const title = "기업 관리";
  const breadcrumbs = usePageBreadcrumbs(title);
  const status = "unavailable";
  const companies = [];
  const [query, setQuery] = useState("");
  const [companyStatus, setCompanyStatus] = useState("all");
  const registered = location.state?.registered;
  const [toast, setToast] = useState(() =>
    registered && !registered.invitationFailed
      ? { tone: "success", message: "초대 메일이 발송되었습니다." }
      : null,
  );
  // 목록 조회 API가 없어 행에 버튼을 둘 수 없다. 방금 등록한 기업만 여기서 다시 보낼 수 있게 한다.
  const [failedInvitation, setFailedInvitation] = useState(
    registered?.invitationFailed ? registered : null,
  );
  const [resending, setResending] = useState(false);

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

  async function handleResend() {
    setResending(true);
    try {
      await resendInvitation(failedInvitation.companyId);
      setFailedInvitation(null);
      setToast({ tone: "success", message: "초대 메일이 발송되었습니다." });
    } catch (error) {
      setToast({ tone: "error", message: getErrorMessage(error) });
    } finally {
      setResending(false);
    }
  }

  const filteredCompanies = companies.filter((company) => {
    const keyword = query.trim().toLowerCase();
    const matchesQuery = `${company.companyName} ${company.companyCode || ""}`
      .toLowerCase()
      .includes(keyword);
    const matchesStatus =
      companyStatus === "all" || company.status === companyStatus;
    return matchesQuery && matchesStatus;
  });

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
      {failedInvitation && (
        <Alert tone="warning">
          <FailedNotice>
            <span>
              {failedInvitation.companyName} · 기업은 등록됐지만 초대 메일
              발송에 실패했습니다.
            </span>
            <Button size="sm" onClick={handleResend} loading={resending}>
              다시 보내기
            </Button>
          </FailedNotice>
        </Alert>
      )}
      <ListCard>
        <ListTitle>등록 기업 목록</ListTitle>
        <Toolbar>
          <SearchBox>
            <Search size={18} aria-hidden="true" />
            <Input
              aria-label="기업 검색"
              placeholder="기업명 또는 기업 코드 검색"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
          </SearchBox>
          <StatusSelect
            aria-label="가입 상태 필터"
            value={companyStatus}
            onChange={(event) => setCompanyStatus(event.target.value)}
          >
            <option value="all">전체 상태</option>
            <option value="NOT_JOINED">초대 필요</option>
            <option value="PENDING">가입 대기</option>
            <option value="COMPLETED">가입 완료</option>
          </StatusSelect>
          <Count>
            총 <strong>{filteredCompanies.length}</strong>개 기업
          </Count>
        </Toolbar>
        {status === "loading" ? (
          <Loading role="status">기업 목록을 불러오는 중입니다.</Loading>
        ) : status === "error" || status === "unavailable" ? (
          <Alert tone="warning">
            기업 목록 조회 API가 아직 없어 실제 목록을 불러올 수 없습니다. 조회
            API가 연결되면 목록이 표시됩니다.
          </Alert>
        ) : (
          <TableWrap>
            <Table>
              <thead>
                <tr>
                  <th>기업명</th>
                  <th>기업 코드</th>
                  <th>최초 담당자</th>
                  <th>등록일</th>
                  <th>가입 상태</th>
                </tr>
              </thead>
              <tbody>
                {filteredCompanies.length ? (
                  filteredCompanies.map((company) => (
                    <tr key={company.companyId}>
                      <td>{company.companyName}</td>
                      <td>{company.companyCode || "미발급"}</td>
                      <td>{company.firstAdminName}</td>
                      <td>{company.createdAt}</td>
                      <td>{company.status}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan="5">
                      <Empty>등록된 기업이 없습니다.</Empty>
                    </td>
                  </tr>
                )}
              </tbody>
            </Table>
          </TableWrap>
        )}
      </ListCard>
    </>
  );
}
