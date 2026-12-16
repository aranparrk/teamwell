import styled, { css } from "styled-components";
import Spinner from "../feedback/Spinner";

/* 버튼 유형 */
const variants = {
  primary: css`
    background: var(--color-brand);
    color: var(--color-on-brand);
    border-color: var(--color-brand);

    &:hover:not(:disabled) {
      background: var(--color-brand-hover);
      border-color: var(--color-brand-hover);
    }
  `,

  secondary: css`
    background: var(--color-surface);
    color: var(--color-text);
    border-color: var(--color-line);

    &:hover:not(:disabled) {
      background: var(--color-bg);
    }
  `,

  outline: css`
    background: transparent;
    color: var(--color-brand);
    border-color: var(--color-brand);

    &:hover:not(:disabled) {
      background: var(--color-lavender);
    }
  `,

  danger: css`
    background: var(--color-danger);
    color: var(--color-on-danger);
    border-color: var(--color-danger);

    &:hover:not(:disabled) {
      background: var(--color-danger-hover);
      border-color: var(--color-danger-hover);
    }
  `,

  ghost: css`
    background: transparent;
    color: var(--color-text-muted);
    border-color: transparent;

    &:hover:not(:disabled) {
      background: var(--color-lavender);
    }
  `,
};

/* 버튼 크기 */
const sizes = {
  sm: css`
    --button-height: var(--layout-button-sm-height);
    padding: var(--space-xs) var(--space-md);
    font-size: var(--font-size-caption);
    --button-icon-size: var(--icon-sm);
  `,

  md: css`
    --button-height: var(--layout-button-height);
    padding: var(--space-sm) var(--space-lg);
    font-size: var(--font-size-body);
    --button-icon-size: var(--icon-md);
  `,

  lg: css`
    --button-height: var(--layout-button-lg-height);
    padding: var(--space-sm) var(--space-xl);
    font-size: var(--font-size-subtitle);
    --button-icon-size: var(--icon-md);
  `,
};

/* 버튼 스타일 */
const StyledButton = styled.button`
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-sm);
  min-height: var(--button-height);

  width: ${({ $fullWidth }) => ($fullWidth ? "100%" : "auto")};

  border: 1px solid transparent;
  border-radius: var(--radius-sm);

  font-family: var(--font-family-base);
  font-weight: var(--font-weight-semibold);
  line-height: var(--line-height-body);

  white-space: nowrap;
  cursor: pointer;

  transition:
    background-color 0.15s ease,
    border-color 0.15s ease,
    color 0.15s ease;

  ${({ $variant }) => variants[$variant] || variants.primary}
  ${({ $size }) => sizes[$size] || sizes.md}

  &:active:not(:disabled) {
    transform: translateY(1px);
  }

  &:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }

  @media (prefers-reduced-motion: reduce) {
    transition: none;
  }
`;

/* 공통 버튼 컴포넌트 */
export default function Button({
  variant = "primary",
  size = "md",
  type = "button",
  disabled = false,
  loading = false,
  fullWidth = false,
  leftIcon,
  rightIcon,
  children,
  ...props
}) {
  return (
    <StyledButton
      {...props}
      type={type}
      $variant={variant}
      $size={size}
      $fullWidth={fullWidth}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
    >
      {loading ? <Spinner label={null} /> : leftIcon}

      {children}

      {!loading && rightIcon}
    </StyledButton>
  );
}
