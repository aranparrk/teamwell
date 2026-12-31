import styled from "styled-components";
import StatusBadge from "../../components/display/StatusBadge";
import { FOLLOW_UP_STATUSES, JUDGMENTS } from "../rules";
import { Row } from "./ui";

// 판정(의사가 낸 결과)은 색칠한 배지, 진행 상태(우리 업무 단계)는 점과 글자로 구분해요.

const Status = styled.span`
  display: inline-flex;
  align-items: center;
  gap: var(--space-xs);
  color: ${({ $color }) => $color};
  font-size: var(--font-size-caption);
  font-weight: var(--font-weight-semibold);
  white-space: nowrap;

  &::before {
    content: "";
    width: var(--space-sm);
    height: var(--space-sm);
    border-radius: var(--radius-full);
    background-color: currentColor;
  }
`;

/** 표에 배지가 많아서 공통 미리보기처럼 아이콘 없이 글자만 보여 줘요. */
export function Badge({ tone, children }) {
  return (
    <StatusBadge tone={tone} showIcon={false}>
      {children}
    </StatusBadge>
  );
}

export function JudgmentBadges({ codes, emptyText = "-" }) {
  if (codes.length === 0) return emptyText;

  return (
    <Row as="span">
      {codes.map((code) => (
        <Badge key={code} tone={JUDGMENTS[code].tone}>
          {JUDGMENTS[code].label}
        </Badge>
      ))}
    </Row>
  );
}

export function FollowUpStatus({ status }) {
  const { label, color } = FOLLOW_UP_STATUSES[status];
  return <Status $color={color}>{label}</Status>;
}

/** 대상 본인이 직접 처리한 기록이 있다는 표시. */
export function SelfHandledBadge() {
  return <Badge tone="info">본인 처리</Badge>;
}

/** 로그인한 보건 담당자 본인의 건이라는 표시. 아직 처리한 기록이 없어도 붙는다. */
export function OwnRecordBadge() {
  return <Badge tone="neutral">본인 건</Badge>;
}

export function ReadBadge({ isRead }) {
  return (
    <Badge tone={isRead ? "success" : "neutral"}>
      {isRead ? "열람" : "미열람"}
    </Badge>
  );
}
