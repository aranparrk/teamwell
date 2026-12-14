import styled from "styled-components";

const StyledButton = styled.button`
  min-height: 44px;
  padding: 0 16px;
  border: 1px solid
    ${({ $variant }) => ($variant === "secondary" ? "#cbd5e1" : "transparent")};
  border-radius: 8px;
  background: ${({ $variant }) =>
    $variant === "secondary" ? "#fff" : "#4f2bd7"};
  color: ${({ $variant }) => ($variant === "secondary" ? "#1f2937" : "#fff")};
  font: inherit;
  font-weight: 600;
  cursor: pointer;

  &:disabled {
    opacity: 0.55;
    cursor: not-allowed;
  }

  &:focus-visible {
    outline: 2px solid #4f2bd7;
    outline-offset: 2px;
  }

  transition:
    background-color 100ms ease,
    border-color 100ms ease;

  &:not(:disabled):hover {
    background-color: ${({ $variant }) =>
      $variant === "secondary" ? "#fff" : "var(--brand-hover)"};
    border-color: ${({ $variant }) =>
      $variant === "secondary" ? "#94a3b8" : "transparent"};
  }
`;

export default function Button({
  children,
  type = "button",
  variant = "primary",
  disabled = false,
  loading = false,
  ...buttonProps
}) {
  return (
    <StyledButton
      {...buttonProps}
      $variant={variant}
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
    >
      {loading ? "처리 중…" : children}
    </StyledButton>
  );
}
