import styled from "styled-components";

const Label = styled.label`
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);
  width: fit-content;
  cursor: pointer;

  &:has(:disabled) {
    opacity: 0.5;
    cursor: not-allowed;
  }
`;

const Control = styled.input`
  appearance: none;
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  inline-size: var(--layout-input-height);
  block-size: var(--icon-md);
  margin: 0;
  padding: 1px 2px;
  border: 1px solid var(--color-text-muted);
  border-radius: var(--radius-full);
  background: var(--color-surface);
  cursor: inherit;

  &::after {
    content: "";
    inline-size: var(--icon-sm);
    block-size: var(--icon-sm);
    border-radius: var(--radius-full);
    background: var(--color-text-muted);
  }

  &:checked {
    justify-content: flex-end;
    background: var(--color-brand);
    border-color: var(--color-brand);
  }

  &:checked::after {
    background: var(--color-on-brand);
  }
`;

export default function Switch({ label, ...props }) {
  return (
    <Label>
      <Control {...props} type="checkbox" role="switch" />
      {label}
    </Label>
  );
}
