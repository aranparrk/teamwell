import styled from "styled-components";

const colors = {
  neutral: { background: "#f1f5f9", text: "#475569" },
  success: { background: "#eaf8ef", text: "#166534" },
  warning: { background: "#fff4df", text: "#92400e" },
  danger: { background: "#fef2f2", text: "#991b1b" },
};

const Badge = styled.span`
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  background-color: ${({ $tone }) => $tone.background};
  color: ${({ $tone }) => $tone.text};
  font-weight: 600;
  white-space: nowrap;
`;

export default function StatusBadge({ tone = "neutral", children }) {
  return <Badge $tone={colors[tone] ?? colors.neutral}>{children}</Badge>;
}
