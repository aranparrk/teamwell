import styled from "styled-components";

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

const RadioWrapper = styled.span`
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
    border-color: var(--color-brand);
  }

  &:checked + span::after {
    background: var(--color-brand);
  }

  &:hover:not(:disabled) + span {
    border-color: var(--color-brand);
  }

  &:focus-visible + span {
    outline: 2px solid var(--color-brand);
    outline-offset: 2px;
  }
`;

const RadioIndicator = styled.span`
  display: flex;
  align-items: center;
  justify-content: center;

  width: 100%;
  height: 100%;

  background: var(--color-surface);
  border: 1px solid var(--color-text-subtle);
  border-radius: var(--radius-full);

  pointer-events: none;

  &::after {
    content: "";
    width: 10px;
    height: 10px;
    border-radius: var(--radius-full);
    background: transparent;
  }

  transition: border-color 0.15s ease;

  @media (prefers-reduced-motion: reduce) {
    transition: none;
  }
`;

export default function Radio({ label, children, ...props }) {
  return (
    <Wrapper>
      <RadioWrapper>
        <StyledInput {...props} type="radio" />

        <RadioIndicator aria-hidden="true" />
      </RadioWrapper>

      {label ?? children}
    </Wrapper>
  );
}
