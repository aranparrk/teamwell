import DataTable from "../../../components/display/DataTable";
import { Badge, JudgmentBadges } from "../../components/Badges";
import { NameButton } from "../../components/ui";
import { EXAM_TYPES } from "../../rules";
import { REVIEW_STATUSES, formatSubmittedAt } from "./examResultLabels";

const getColumns = (onSelect) => [
  {
    key: "name",
    header: "대상자",
    render: ({ submissionId, employeeName }) => (
      <NameButton type="button" onClick={() => onSelect(submissionId)}>
        {employeeName}
      </NameButton>
    ),
  },
  { key: "employeeNo", header: "사번", render: (row) => row.employeeNo },
  {
    key: "department",
    header: "부서",
    render: ({ department }) => department ?? "-",
  },
  {
    key: "examType",
    header: "결과지 종류",
    render: ({ examType, roundNo }) => `${EXAM_TYPES[examType]} ${roundNo}회차`,
  },
  {
    key: "submittedAt",
    header: "제출 시각",
    render: ({ submittedAt }) => formatSubmittedAt(submittedAt),
  },
  {
    key: "judgments",
    header: "판정",
    render: ({ judgments }) => <JudgmentBadges codes={judgments} />,
  },
  {
    key: "reviewStatus",
    header: "결과지 확인",
    render: ({ reviewStatus }) => {
      const { label, tone } = REVIEW_STATUSES[reviewStatus];
      return <Badge tone={tone}>{label}</Badge>;
    },
  },
  {
    key: "needsCheck",
    header: "추출 확인",
    render: ({ needsCheck }) =>
      needsCheck ? <Badge tone="warning">확인 필요</Badge> : "-",
  },
];

/** 건강검진 결과 표. 이름을 누르면 onSelect(결과지 번호)를 불러 상세 창을 열어요. */
export default function ExamResultTable({ rows, onSelect }) {
  return (
    <DataTable
      bleed
      label="건강검진 결과 목록"
      columns={getColumns(onSelect)}
      rows={rows}
      getRowKey={(row) => row.submissionId}
      emptyMessage="조건에 맞는 결과지가 없어요."
    />
  );
}
