import styled from "styled-components";

const colors = {
  info: { background: "#f0ebff", text: "#4f2bd7" },
  success: { background: "#eaf8ef", text: "#166534" },
  error: { background: "#fef2f2", text: "#991b1b" },
};

const Message = styled.div`
  padding: 12px 16px;
  border-radius: 8px;
  background-color: ${({ $tone }) => $tone.background};
  color: ${({ $tone }) => $tone.text};
`;

export default function Alert({ tone = "info", children }) {
  return (
    <Message
      $tone={colors[tone] ?? colors.info}
      role={tone === "error" ? "alert" : "status"}
    >
      {children}
    </Message>
  );
}
