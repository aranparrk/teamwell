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

export function ReadBadge({ isRead }) {
  return (
    <Badge tone={isRead ? "success" : "neutral"}>
      {isRead ? "열람" : "미열람"}
    </Badge>
  );
}
