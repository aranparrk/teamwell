import { useLocation, useNavigate, useParams } from "react-router";
import styled from "styled-components";
import Card from "../../../components/display/Card";
import DataTable from "../../../components/display/DataTable";
import ErrorState from "../../../components/feedback/ErrorState";
import Skeleton from "../../../components/feedback/Skeleton";
import Button from "../../../components/form/Button";
import PageHeader from "../../../components/layout/PageHeader";
import { usePageBreadcrumbs } from "../../../routes/usePageBreadcrumbs";
import { formatExaminedOn, getExamName } from "./examResultView";
import JudgmentBadges from "./JudgmentBadges";
import useMyExamResult from "./useMyExamResult";

const Sections = styled.div`
  display: grid;
  gap: var(--space-xl);
`;

const Muted = styled.p`
  color: var(--color-text-muted);
  font-size: var(--font-size-caption);
`;

// 검진기관이 쓴 줄바꿈을 그대로 보여 준다.
const Finding = styled.p`
  white-space: pre-wrap;
  overflow-wrap: anywhere;
`;

const COLUMNS = [
  { key: "itemName", header: "항목" },
  {
    key: "value",
    header: "결과",
    // 수치와 문자 값 중 하나는 반드시 있다. 수치 0도 결과이므로 ||를 쓰지 않는다.
    render: ({ numericValue, textValue, unit }) =>
      [numericValue ?? textValue, unit]
        .filter((part) => part != null)
        .join(" "),
  },
  {
    key: "referenceRange",
    header: "참고치",
    render: ({ referenceRange }) => referenceRange ?? "-",
  },
];

/** 검진 결과 상세(EMP-01, /me/exams/results/:submissionId). 판정·검사 수치·종합 소견을 보여 준다. */
export default function ExamResultDetailPage() {
  const title = "검진 결과 상세";
  const breadcrumbs = usePageBreadcrumbs(title, [
    { label: "검진 결과 및 이력" },
  ]);
  const navigate = useNavigate();
  const { state } = useLocation();
  const { submissionId } = useParams();
  const { status, result, errorMessage, reload } =
    useMyExamResult(submissionId);

  return (
    <>
      <PageHeader title={title} breadcrumbs={breadcrumbs} />
      <Sections>
        {status === "loading" && (
          <Skeleton height="var(--layout-chart-height)" />
        )}
        {status === "error" && (
          <Card>
            <ErrorState
              title="검진 결과를 불러오지 못했어요."
              description={errorMessage}
              onRetry={reload}
            />
          </Card>
        )}
        {status === "success" && (
          <>
            <Card
              title={getExamName(result)}
              actions={<JudgmentBadges judgments={result.judgments} />}
            >
              <Muted>검진일 {formatExaminedOn(result.examinedOn)}</Muted>
            </Card>
            <Card title="종합 소견">
              {result.overallFinding ? (
                <Finding>{result.overallFinding}</Finding>
              ) : (
                <Muted>결과지에 적힌 종합 소견이 없어요.</Muted>
              )}
            </Card>
            <Card title="검사 항목">
              <DataTable
                label="검사 항목별 결과"
                columns={COLUMNS}
                rows={result.items}
                bleed
                getRowKey={(row) => row.itemCode}
                emptyMessage="등록된 검사 항목이 없어요."
              />
            </Card>
          </>
        )}
        <div>
          <Button
            variant="secondary"
            onClick={() => navigate(state?.listPath ?? "/me/exams")}
          >
            목록으로
          </Button>
        </div>
      </Sections>
    </>
  );
}
