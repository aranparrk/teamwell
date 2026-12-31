import DataTable from "../../../components/display/DataTable";
import Button from "../../../components/form/Button";
import { JudgmentBadges, OwnRecordBadge } from "../../components/Badges";
import { Row } from "../../components/ui";
import { formatSubmittedAt } from "../examResults/examResultLabels";

const getColumns = (onDesignate) => [
  {
    key: "name",
    header: "대상자",
    render: ({ employeeName, ownRecord }) =>
      ownRecord ? (
        <Row as="span">
          {employeeName}
          <OwnRecordBadge />
        </Row>
      ) : (
        employeeName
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
    key: "approvedAt",
    header: "승인 시각",
    render: ({ approvedAt }) => formatSubmittedAt(approvedAt),
  },
  {
    key: "action",
    header: "할 일",
    render: (row) => (
      <Button
        size="sm"
        variant="secondary"
        aria-label={`${row.employeeName} 사후관리 대상으로 지정`}
        onClick={() => onDesignate(row)}
      >
        대상으로 지정
      </Button>
    ),
  },
];

/** 사후관리 후보 표. "대상으로 지정"을 누르면 onDesignate(후보 한 줄)를 불러요. */
export default function CandidateTable({ rows, onDesignate }) {
  return (
    <DataTable
      bleed
      label="사후관리 후보 목록"
      columns={getColumns(onDesignate)}
      rows={rows}
      getRowKey={(row) => row.submissionId}
      emptyMessage="지금 사후관리 대상으로 지정할 후보가 없어요."
    />
  );
}
