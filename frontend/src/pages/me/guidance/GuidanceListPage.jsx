import { useNavigate } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import DataTable from "../../../components/display/DataTable";
import StatusBadge from "../../../components/display/StatusBadge";
import EmptyState from "../../../components/feedback/EmptyState";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import PageHeader from "../../../components/layout/PageHeader";
import Pagination from "../../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import { formatDateTime } from "../submission/reviewStatus";
import CaseStatusBadge from "./CaseStatusBadge";
import useMyGuidances from "./useMyGuidances";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const COLUMNS = [
  { key: "title", header: "제목" },
  {
    key: "sentAt",
    header: "받은 시각",
    render: ({ sentAt }) => formatDateTime(sentAt),
  },
  {
    key: "readAt",
    header: "확인 여부",
    render: ({ readAt }) => (
      <StatusBadge tone={readAt ? "neutral" : "warning"}>
        {readAt ? "확인함" : "확인 전"}
      </StatusBadge>
    ),
  },
  {
    key: "checklist",
    header: "실천 항목",
    render: ({ checklistTotal, checklistCompleted }) =>
      checklistTotal === 0
        ? "없음"
        : `${checklistTotal}개 중 ${checklistCompleted}개 완료`,
  },
  {
    key: "caseStatus",
    header: "사후관리 상태",
    render: ({ caseStatus }) => <CaseStatusBadge status={caseStatus} />,
  },
];

/** 받은 사후관리 안내 목록(EMP-03, /me/guidance). */
export default function GuidanceListPage() {
  const title = "사후관리 안내";
  const breadcrumbs = usePageBreadcrumbs(title);
  const navigate = useNavigate();
  const { status, items, totalPages, errorMessage, page, changePage, reload } =
    useMyGuidances();
  const columns = [
    ...COLUMNS,
    {
      key: "open",
      header: "안내 보기",
      render: (guidance) => (
        <Button
          variant="outline"
          size="sm"
          aria-label={`${guidance.title} (${formatDateTime(guidance.sentAt)}) 보기`}
          onClick={() => navigate(`/me/guidance/${guidance.notificationId}`)}
        >
          보기
        </Button>
      ),
    },
  ];

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      {status === "loading" && <Skeleton height="var(--layout-chart-height)" />}
      {status === "error" && (
        <Card>
          <ErrorState
            title="안내를 불러오지 못했어요."
            description={errorMessage}
            onRetry={reload}
          />
        </Card>
      )}
      {status === "success" &&
        (items.length === 0 ? (
          <Card>
            <EmptyState
              title="받은 안내가 없어요."
              description="보건 담당자가 안내를 보내면 이곳에 보여요."
            />
          </Card>
        ) : (
          <Sections>
            <Card title="받은 안내">
              <DataTable
                label="받은 사후관리 안내"
                columns={columns}
                rows={items}
                bleed
                getRowKey={(row) => row.notificationId}
              />
            </Card>
            {/* 서버는 0쪽부터, Pagination은 1쪽부터 센다. */}
            <Pagination
              page={page + 1}
              totalPages={totalPages}
              onPageChange={(next) => changePage(next - 1)}
            />
          </Sections>
        ))}
    </>
  );
}
