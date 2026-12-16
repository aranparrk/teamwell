import styled from "styled-components";
import { Check } from "lucide-react";
import Icon from "../Icon";

const Wrapper = styled.label`
  display: inline-flex;
  align-items: center;
  gap: var(--space-sm);

  width: fit-content;

  font-size: var(--font-size-body);
  color: var(--color-text);
  cursor: pointer;

  &:has(input:disabled) {
    opacity: 0.5;
    cursor: not-allowed;
  }
`;

const CheckboxWrapper = styled.span`
  position: relative;
  display: inline-flex;
  flex-shrink: 0;

  width: var(--icon-menu);
  height: var(--icon-menu);
`;

const StyledInput = styled.input`
  position: absolute;
  inset: 0;

  width: 100%;
  height: 100%;
  margin: 0;
  opacity: 0;

  cursor: inherit;

  &:checked + span {
    background: var(--color-brand);
    border-color: var(--color-brand);
    color: var(--color-on-brand);
  }

  &:hover:not(:disabled) + span {
    border-color: var(--color-brand);
  }

  &:focus-visible + span {
    outline: 2px solid var(--color-brand);
    outline-offset: 2px;
  }

  &:disabled + span {
    cursor: not-allowed;
  }
`;

const CheckIndicator = styled.span`
  display: flex;
  align-items: center;
  justify-content: center;

  width: 100%;
  height: 100%;

  background: var(--color-surface);
  border: 1px solid var(--color-text-subtle);
  border-radius: var(--radius-xs);
  color: transparent;

  pointer-events: none;

  transition:
    background-color 0.15s ease,
    border-color 0.15s ease;

  @media (prefers-reduced-motion: reduce) {
    transition: none;
  }
`;

export default function Checkbox({ label, children, ...props }) {
  return (
    <Wrapper>
      <CheckboxWrapper>
        <StyledInput {...props} type="checkbox" />

        <CheckIndicator aria-hidden="true">
          <Icon icon={Check} size="sm" />
        </CheckIndicator>
      </CheckboxWrapper>

      {label ?? children}
    </Wrapper>
  );
}
