import styled from "styled-components";
import { ChevronDown } from "lucide-react";
import Icon from "../Icon";

const SelectWrapper = styled.div`
  position: relative;
  width: 100%;
  min-width: 0;
`;

const StyledSelect = styled.select`
  appearance: none;

  width: 100%;
  height: var(--layout-input-height);
  padding: 0 calc(var(--space-md) + var(--icon-sm) + var(--space-sm)) 0
    var(--space-md);

  background: var(--color-surface);
  color: var(--color-text);

  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);

  font-size: var(--font-size-body);
  font-weight: var(--font-weight-regular);
  line-height: var(--line-height-body);

  cursor: pointer;

  &:hover:not(:disabled) {
    border-color: var(--color-text-subtle);
  }

  &:focus {
    outline: none;
    border-color: var(--color-brand);
    box-shadow: 0 0 0 2px var(--color-lavender);
  }

  &:invalid {
    color: var(--color-text-muted);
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

  option {
    color: var(--color-text);
    background: var(--color-surface);
  }
`;

const SelectIcon = styled(Icon)`
  position: absolute;
  top: 50%;
  inset-inline-end: var(--space-md);
  transform: translateY(-50%);

  color: var(--color-text-muted);
  pointer-events: none;
`;

export default function Select({
  options = [],
  placeholder,
  error = false,
  children,
  ...props
}) {
  return (
    <SelectWrapper>
      <StyledSelect aria-invalid={Boolean(error)} {...props}>
        {placeholder && (
          <option value="" disabled>
            {placeholder}
          </option>
        )}

        {options.map((option) => (
          <option
            key={option.value}
            value={option.value}
            disabled={option.disabled}
          >
            {option.label}
          </option>
        ))}

        {children}
      </StyledSelect>

      <SelectIcon icon={ChevronDown} size="sm" />
    </SelectWrapper>
  );
}
