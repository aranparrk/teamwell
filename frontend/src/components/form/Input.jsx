import styled from "styled-components";

const StyledInput = styled.input`
  width: 100%;
  min-width: 0;
  height: var(--layout-input-height);
  padding: 0 var(--space-md);

  background: var(--color-surface);
  color: var(--color-text);

  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);

  font-family: var(--font-family-base);
  font-size: var(--font-size-body);
  font-weight: var(--font-weight-regular);
  line-height: var(--line-height-body);

  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;

  &::placeholder {
    color: var(--color-text-muted);
  }

  &:hover:not(:disabled):not(:read-only) {
    border-color: var(--color-text-subtle);
  }

  &:focus {
    outline: none;
    border-color: var(--color-brand);
    box-shadow: 0 0 0 2px var(--color-lavender);
  }

  &[aria-invalid="true"] {
    border-color: var(--color-error-text);
  }

  &[aria-invalid="true"]:focus {
    box-shadow: 0 0 0 2px var(--color-error-bg);
  }

  &:disabled {
    background: var(--color-bg);
    color: var(--color-text-subtle);
    cursor: not-allowed;
  }

  &:read-only:not(:disabled) {
    background: var(--color-bg);
  }

  @media (prefers-reduced-motion: reduce) {
    transition: none;
  }
`;

export default function Input({ type = "text", error = false, ...props }) {
  return <StyledInput type={type} aria-invalid={Boolean(error)} {...props} />;
}
