import { useId } from "react";
import styled from "styled-components";

const Field = styled.div`
  display: grid;
  gap: 6px;
`;

const Label = styled.label`
  font-weight: 600;
`;

const Input = styled.input`
  box-sizing: border-box;
  width: 100%;
  min-height: 44px;
  padding: 0 12px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  font: inherit;

  &[aria-invalid="true"] {
    border-color: #b42318;
  }

  &:focus-visible {
    outline: 2px solid #4f2bd7;
    outline-offset: 2px;
  }
`;

const ErrorMessage = styled.p`
  margin: 0;
  color: #b42318;
  font-size: 0.875rem;
`;

export default function FormField({
  label,
  id,
  error,
  required = false,
  className,
  "aria-describedby": describedBy,
  ...inputProps
}) {
  const generatedId = useId();
  const inputId = id ?? generatedId;
  const errorId = `${inputId}-error`;
  const descriptionIds = [describedBy, error ? errorId : undefined]
    .filter(Boolean)
    .join(" ");

  return (
    <Field className={className}>
      <Label htmlFor={inputId}>
        {label}
        {required && <span aria-hidden="true"> *</span>}
      </Label>

      <Input
        {...inputProps}
        id={inputId}
        required={required}
        aria-invalid={error ? true : undefined}
        aria-describedby={descriptionIds || undefined}
      />

      {error && <ErrorMessage id={errorId}>{error}</ErrorMessage>}
    </Field>
  );
}
