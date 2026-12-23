import DataTable from "../../../components/display/DataTable";
import { Badge, FollowUpStatus, JudgmentBadges } from "../../components/Badges";
import { NameButton } from "../../components/ui";
import { formatDate } from "../../rules";
import {
  REVIEW_STATUSES,
  formatSubmittedAt,
} from "../examResults/examResultLabels";

const getColumns = (onSelect) => [
  {
    key: "name",
    header: "대상자",
    render: ({ caseId, employeeName }) => (
      <NameButton type="button" onClick={() => onSelect(caseId)}>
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
    key: "judgments",
    header: "판정",
    render: ({ judgments }) => <JudgmentBadges codes={judgments} />,
  },
  {
    key: "status",
    header: "진행 상태",
    render: ({ status }) => <FollowUpStatus status={status} />,
  },
  {
    key: "designatedAt",
    header: "지정일",
    render: ({ designatedAt }) => formatSubmittedAt(designatedAt),
  },
  {
    key: "lastSentAt",
    header: "마지막 안내",
    render: ({ lastSentAt }) =>
      lastSentAt ? formatSubmittedAt(lastSentAt) : "-",
  },
  {
    key: "additionalExamDueOn",
    header: "결과지 기한",
    render: ({ additionalExamDueOn }) => formatDate(additionalExamDueOn),
  },
  {
    key: "additionalExamReviewStatus",
    header: "추가검진 결과지",
    render: ({ additionalExamDueOn, additionalExamReviewStatus }) => {
      if (additionalExamReviewStatus) {
        const { label, tone } = REVIEW_STATUSES[additionalExamReviewStatus];
        return <Badge tone={tone}>{label}</Badge>;
      }
      return additionalExamDueOn ? <Badge tone="neutral">제출 전</Badge> : "-";
    },
  },
];

/** 사후관리 대상자 표. 이름을 누르면 onSelect(사후관리 번호)를 불러 상세 창을 열어요. */
export default function FollowUpCaseTable({ rows, onSelect }) {
  return (
    <DataTable
      bleed
      label="사후관리 대상자 목록"
      columns={getColumns(onSelect)}
      rows={rows}
      getRowKey={(row) => row.caseId}
      emptyMessage="조건에 맞는 대상자가 없어요."
    />
  );
}
