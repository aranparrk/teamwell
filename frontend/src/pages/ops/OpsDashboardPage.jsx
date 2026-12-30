import { useEffect, useState } from "react";
import { Building2, Clock, Mail, Plus } from "lucide-react";
import { useNavigate } from "react-router";
import styled from "styled-components";
import { getErrorMessage } from "../../api/errorMessage";
import { getCompanies } from "../../api/opsCompanyApi";
import {
  getDashboardMetrics,
  getRecentCompanies,
  getUsageTrends,
} from "../../api/opsDashboardApi";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import StatCard from "../../components/display/StatCard";
import StatusBadge from "../../components/display/StatusBadge";
import ErrorState from "../../components/feedback/ErrorState";
import Spinner from "../../components/feedback/Spinner";
import Toast from "../../components/feedback/Toast";
import Button from "../../components/form/Button";
import PageHeader from "../../components/layout/PageHeader";
import InviteRequiredCard from "./InviteRequiredCard";
import UsageTrendCard from "./UsageTrendCard";
import { formatRegisteredDate, getSignupSummaryBadge } from "./companyLabels";
import useDashboardData from "./useDashboardData";

const INVITE_REQUIRED_SIZE = 5;
const TOAST_DURATION_MS = 5000;

const Stack = styled.div`
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: var(--space-lg);
`;

const Columns = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(300px, 100%), 1fr));
  gap: var(--space-lg);
`;

const RECENT_COLUMNS = [
  { key: "companyName", header: "기업명" },
  {
    key: "createdAt",
    header: "등록일",
    render: ({ createdAt }) => formatRegisteredDate(createdAt),
  },
  {
    key: "signupStatus",
    header: "담당자 가입 상태",
    render: (company) => {
      const { label, tone } = getSignupSummaryBadge(company);
      return <StatusBadge tone={tone}>{label}</StatusBadge>;
    },
  },
];

function getInviteRequiredCompanies() {
  return getCompanies({
    status: "INVITE_REQUIRED",
    page: 0,
    size: INVITE_REQUIRED_SIZE,
  });
}

/** 불러오는 중과 실패는 카드 자리에 보여 주고, 받은 뒤에 내용을 그린다. */
function DashboardSection({ title, section, children }) {
  if (section.status === "ready") {
    return children(section.data);
  }
  return (
    <Card title={title}>
      {section.status === "loading" ? (
        <Spinner label={`${title} 정보를 불러오는 중입니다.`} />
      ) : (
        <ErrorState
          title={`${title} 정보를 불러오지 못했습니다.`}
          description={getErrorMessage(section.error)}
          onRetry={section.retry}
        />
      )}
    </Card>
  );
}

/** 운영자 로그인 후 첫 화면(OPS-01, API-OPS-001~004·007). */
export default function OpsDashboardPage() {
  const navigate = useNavigate();
  const [toast, setToast] = useState(null);
  const [refreshCount, setRefreshCount] = useState(0);
  const metrics = useDashboardData(getDashboardMetrics, refreshCount);
  const inviteRequired = useDashboardData(
    getInviteRequiredCompanies,
    refreshCount,
  );
  const trends = useDashboardData(getUsageTrends, refreshCount);
  const recent = useDashboardData(getRecentCompanies, refreshCount);

  useEffect(() => {
    if (!toast) {
      return undefined;
    }
    const timer = setTimeout(() => setToast(null), TOAST_DURATION_MS);
    return () => clearTimeout(timer);
  }, [toast]);

  function handleSent(result) {
    setToast(result);
    // 발송에 실패해도 서버의 초대 상태는 바뀌므로 숫자와 목록을 다시 받는다.
    setRefreshCount((count) => count + 1);
  }

  return (
    <>
      <PageHeader
        title="서비스 운영 대시보드"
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
      <Stack>
        <DashboardSection title="운영 지표" section={metrics}>
          {(data) => (
            <Columns>
              <StatCard
                label="등록 기업"
                value={data.totalCompanies.toLocaleString("ko-KR")}
                unit="개"
                icon={Building2}
              />
              <StatCard
                label="담당자 가입 대기"
                value={data.pendingCompanies.toLocaleString("ko-KR")}
                unit="개"
                icon={Clock}
              />
              <StatCard
                label="초대 확인 필요"
                value={data.actionRequiredCompanies.toLocaleString("ko-KR")}
                unit="개"
                icon={Mail}
              />
            </Columns>
          )}
        </DashboardSection>
        <Columns>
          <DashboardSection title="기업 이용 현황" section={trends}>
            {(data) => <UsageTrendCard trends={data} />}
          </DashboardSection>
          <DashboardSection title="초대 확인 필요" section={inviteRequired}>
            {(data) => (
              <InviteRequiredCard companies={data} onSent={handleSent} />
            )}
          </DashboardSection>
        </Columns>
        <DashboardSection title="최근 등록 기업" section={recent}>
          {(data) => (
            <Card
              title="최근 등록 기업"
              actions={
                <Button
                  size="sm"
                  variant="ghost"
                  onClick={() => navigate("/ops/companies")}
                >
                  전체보기
                </Button>
              }
            >
              <DataTable
                bleed
                label="최근 등록 기업"
                columns={RECENT_COLUMNS}
                rows={data}
                getRowKey={({ companyId }) => companyId}
                emptyMessage="등록된 기업이 없습니다."
              />
            </Card>
          )}
        </DashboardSection>
      </Stack>
    </>
  );
}
