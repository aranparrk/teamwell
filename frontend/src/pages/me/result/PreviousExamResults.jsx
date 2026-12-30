import { useNavigate } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import DataTable from "../../../components/display/DataTable";
import EmptyState from "../../../components/feedback/EmptyState";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import Pagination from "../../../components/navigation/Pagination";
import { getMyPreviousExamResults } from "../../../api/myExamResultApi";
import { formatDateTime } from "../submission/reviewStatus";
import { formatExaminedOn } from "./examResultView";
import JudgmentBadges from "./JudgmentBadges";
import useMyExamResults from "./useMyExamResults";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

// 상세에서 목록으로 돌아올 때 이 탭이 다시 열리게 한다.
const PREVIOUS_LIST_PATH = "/me/exams?tab=previous";

const COLUMNS = [
  { key: "companyName", header: "이전 직장" },
  {
    key: "employmentEndedAt",
    header: "소속 종료일",
    // 한국 시각 "YYYY-MM-DD HH:mm"에서 날짜만 쓴다.
    render: ({ employmentEndedAt }) =>
      formatDateTime(employmentEndedAt).slice(0, 10),
  },
  {
    key: "examYear",
    header: "검진 연도",
    render: ({ examYear }) => `${examYear}년`,
  },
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

/**
 * 이전 직장에서 승인된 본인 검진 결과 목록(API-EMP-010).
 * 조회할 때마다 열람 기록이 남으므로, 사용자가 이전 직장 탭을 열었을 때만 그린다.
 */
export default function PreviousExamResults() {
  const navigate = useNavigate();
  const { status, items, totalPages, errorMessage, page, changePage, reload } =
    useMyExamResults(10, getMyPreviousExamResults);
  const columns = [
    ...COLUMNS,
    {
      key: "open",
      header: "결과 보기",
      render: (result) => (
        <Button
          variant="outline"
          size="sm"
          aria-label={`${result.companyName} ${result.examYear}년 검진 (${formatExaminedOn(result.examinedOn)}) 결과 보기`}
          onClick={() =>
            navigate(`/me/exams/results/${result.submissionId}`, {
              state: { listPath: PREVIOUS_LIST_PATH },
            })
          }
        >
          보기
        </Button>
      ),
    },
  ];

  return (
    <>
      {status === "loading" && <Skeleton height="var(--layout-chart-height)" />}
      {status === "error" && (
        <Card>
          <ErrorState
            title="이전 직장 검진 결과를 불러오지 못했어요."
            description={errorMessage}
            onRetry={reload}
          />
        </Card>
      )}
      {status === "success" &&
        (items.length === 0 ? (
          <Card>
            <EmptyState
              title="이전 직장의 검진 결과가 없어요."
              description="회사를 옮긴 뒤 기존 계정을 연결하면, 이전 직장에서 승인된 결과가 이곳에 보여요."
            />
          </Card>
        ) : (
          <Sections>
            <Card title="이전 직장 검진 결과">
              <DataTable
                label="이전 직장 검진 결과"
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
