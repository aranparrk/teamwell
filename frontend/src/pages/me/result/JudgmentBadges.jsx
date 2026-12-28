import styled from "styled-components";
import StatusBadge from "../../../components/display/StatusBadge";
import { JUDGMENT_VIEW } from "./examResultView";

const Badges = styled.span`
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
`;

/** 공식 판정 배지 묶음. 모르는 판정 값이 오면 값을 그대로 보여 주고 중립 색으로 둔다. */
export default function JudgmentBadges({ judgments }) {
  if (judgments.length === 0) return "판정 없음";
  return (
    <Badges>
      {judgments.map((judgment) => (
        <StatusBadge
          key={judgment}
          tone={JUDGMENT_VIEW[judgment]?.tone ?? "neutral"}
        >
          {JUDGMENT_VIEW[judgment]?.label ?? judgment}
        </StatusBadge>
      ))}
    </Badges>
  );
}
