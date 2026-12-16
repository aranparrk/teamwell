import styled from "styled-components";

const StyledTextarea = styled.textarea`
  display: block;

  width: 100%;
  min-width: 0;
  min-height: 100px;
  padding: var(--space-md);

  background: var(--color-surface);
  color: var(--color-text);

  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);

  font-family: inherit;
  font-size: var(--font-size-body-long);
  font-weight: var(--font-weight-regular);
  line-height: var(--line-height-body-long);

  resize: vertical;

  &::placeholder {
    color: var(--color-text-muted);
  }

  &:hover:not(:disabled) {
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

  &:read-only {
    background: var(--color-bg);
  }

  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;

  @media (prefers-reduced-motion: reduce) {
    transition: none;
  }
`;

export default function Textarea({ rows = 4, error = false, ...props }) {
  return (
    <StyledTextarea rows={rows} aria-invalid={Boolean(error)} {...props} />
  );
}
