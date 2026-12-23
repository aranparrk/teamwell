import { useNavigate } from "react-router";
import styled from "styled-components";
import Card from "../../components/display/Card";
import DataTable from "../../components/display/DataTable";
import StatusBadge from "../../components/display/StatusBadge";
import Button from "../../components/form/Button";
import {
  ATTENDANCE_STATUS_VIEW,
  EXAM_TYPE_LABELS,
  formatDate,
} from "./examScheduleUtils";

const RowActions = styled.div`
  display: flex;
  gap: var(--space-sm);
`;

const COLUMNS = [
  {
    key: "exam",
    header: "검진",
    render: ({ examYear, examType, roundNo }) =>
      `${examYear}년 ${EXAM_TYPE_LABELS[examType] ?? examType} ${roundNo}차`,
  },
  {
    key: "scheduledOn",
    header: "예정일",
    render: ({ scheduledOn }) => formatDate(scheduledOn),
  },
  {
    key: "reportedExamOn",
    header: "신고한 검진일",
    render: ({ reportedExamOn }) => formatDate(reportedExamOn),
  },
  {
    key: "dueOn",
    header: "제출 기한",
    render: ({ dueOn }) => formatDate(dueOn),
  },
  {
    key: "attendanceStatus",
    header: "수검 상태",
    render: ({ attendanceStatus }) => {
      const view = ATTENDANCE_STATUS_VIEW[attendanceStatus];
      // 모르는 상태 값이 오면 값을 그대로 보여 주고 중립 색으로 둔다.
      return (
        <StatusBadge tone={view?.tone ?? "neutral"}>
          {view?.label ?? attendanceStatus}
        </StatusBadge>
      );
    },
  },
];

/**
 * 내 검진 일정 목록 카드(EMP-01 일정 영역).
 * @param {{ items: object[] }} props API-EMP-002의 data.items
 */
export default function ExamScheduleList({ items }) {
  const navigate = useNavigate();
  const columns = [
    ...COLUMNS,
    {
      key: "submission",
      header: "결과지",
      render: ({ assignmentId, examYear, examType }) => {
        const examName = `${examYear}년 ${EXAM_TYPE_LABELS[examType] ?? examType}`;
        return (
          <RowActions>
            <Button
              variant="outline"
              size="sm"
              aria-label={`${examName} 결과지 제출`}
              onClick={() => navigate(`/me/exams/${assignmentId}/submit`)}
            >
              결과지 제출
            </Button>
            <Button
              variant="secondary"
              size="sm"
              aria-label={`${examName} 제출 현황`}
              onClick={() => navigate(`/me/exams/${assignmentId}/submissions`)}
            >
              제출 현황
            </Button>
          </RowActions>
        );
      },
    },
  ];
  return (
    <Card title="검진 일정">
      <DataTable
        label="내 검진 일정"
        columns={columns}
        rows={items}
        bleed
        getRowKey={(row) => row.assignmentId}
        emptyMessage="등록된 검진 일정이 없어요."
      />
    </Card>
  );
}
