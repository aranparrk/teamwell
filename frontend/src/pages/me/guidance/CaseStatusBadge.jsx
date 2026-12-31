import StatusBadge from "../../../components/display/StatusBadge";
import { CASE_STATUS_VIEW } from "./caseStatus";

/** 사후관리 상태 배지. 모르는 상태 값이 오면 값을 그대로 보여 주고 중립 색으로 둔다. */
export default function CaseStatusBadge({ status }) {
  const view = CASE_STATUS_VIEW[status];
  return (
    <StatusBadge tone={view?.tone ?? "neutral"}>
      {view?.label ?? status}
    </StatusBadge>
  );
}
