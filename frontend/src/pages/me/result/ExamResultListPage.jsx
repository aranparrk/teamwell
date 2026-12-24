import { useNavigate } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import DataTable from "../../../components/display/DataTable";
import EmptyState from "../../../components/feedback/EmptyState";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import PageHeader from "../../../components/layout/PageHeader";
import Pagination from "../../../components/navigation/Pagination";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import { formatExaminedOn, getExamName } from "./examResultView";
import JudgmentBadges from "./JudgmentBadges";
import useMyExamResults from "./useMyExamResults";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const COLUMNS = [
  { key: "exam", header: "검진", render: getExamName },
  {
    key: "examinedOn",
    header: "검진일",
    render: ({ examinedOn }) => formatExaminedOn(examinedOn),
  },
  {
    key: "judgments",
    header: "판정",
    render: ({ judgments }) => <JudgmentBadges judgments={judgments} />,
  },
];

/** 검진 결과 및 이력(EMP-01, /me/exams). 보건 담당자가 승인한 본인 결과만 보여 준다. */
export default function ExamResultListPage() {
  const title = "검진 결과 및 이력";
  const breadcrumbs = usePageBreadcrumbs(title);
  const navigate = useNavigate();
  const { status, items, totalPages, errorMessage, page, changePage, reload } =
    useMyExamResults();
  const columns = [
    ...COLUMNS,
    {
      key: "open",
      header: "결과 보기",
      render: (result) => (
        <Button
          variant="outline"
          size="sm"
          aria-label={`${getExamName(result)} (${formatExaminedOn(result.examinedOn)}) 결과 보기`}
          onClick={() => navigate(`/me/exams/results/${result.submissionId}`)}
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
            title="검진 결과를 불러오지 못했어요."
            description={errorMessage}
            onRetry={reload}
          />
        </Card>
      )}
      {status === "success" &&
        (items.length === 0 ? (
          <Card>
            <EmptyState
              title="아직 볼 수 있는 검진 결과가 없어요."
              description="제출한 결과지를 보건 담당자가 확인해 승인하면 이곳에 보여요."
            />
          </Card>
        ) : (
          <Sections>
            <Card title="검진 결과">
              <DataTable
                label="내 검진 결과"
                columns={columns}
                rows={items}
                bleed
                getRowKey={(row) => row.submissionId}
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
