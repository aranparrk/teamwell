import { useId, cloneElement, isValidElement } from "react";
import styled from "styled-components";
import { CircleAlert } from "lucide-react";
import Icon from "../Icon";
import Input from "./Input";

const FieldWrapper = styled.div`
  display: flex;
  flex-direction: column;
  gap: var(--space-xs);
  width: 100%;
  min-width: 0;
`;

const Label = styled.label`
  display: flex;
  align-items: center;
  gap: var(--space-xs);

  font-size: var(--font-size-body);
  font-weight: var(--font-weight-semibold);
  color: var(--color-text);
`;

const RequiredMark = styled.span`
  color: var(--color-error-text);
`;

const HelperText = styled.p`
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  color: var(--color-text-muted);
`;

const ErrorMessage = styled.p`
  display: flex;
  align-items: center;
  gap: var(--space-xs);

  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);
  color: var(--color-error-text);
`;

export default function FormField({
  id,
  label,
  required,
  helperText,
  error,
  children,
  className,
  "aria-describedby": describedByProp,
  ...inputProps
}) {
  const generatedId = useId();
  const control = children ?? <Input {...inputProps} />;
  const fieldId = id ?? control?.props?.id ?? generatedId;
  const isRequired = required ?? control?.props?.required;

  const helperId = `${fieldId}-helper`;
  const errorId = `${fieldId}-error`;

  const describedBy = [
    describedByProp,
    control?.props?.["aria-describedby"],
    helperText && !error ? helperId : null,
    error ? errorId : null,
  ]
    .filter(Boolean)
    .join(" ");

  return (
    <FieldWrapper className={className}>
      {label && (
        <Label htmlFor={fieldId}>
          {label}
          {isRequired && <RequiredMark aria-hidden="true">*</RequiredMark>}
        </Label>
      )}

      {isValidElement(control)
        ? cloneElement(control, {
            id: fieldId,
            required: isRequired,
            ...(error && { "aria-invalid": true }),
            "aria-describedby": describedBy || undefined,
          })
        : control}

      {error ? (
        <ErrorMessage id={errorId} role="alert">
          <Icon icon={CircleAlert} size="sm" />
          {error}
        </ErrorMessage>
      ) : (
        helperText && <HelperText id={helperId}>{helperText}</HelperText>
      )}
    </FieldWrapper>
  );
}
