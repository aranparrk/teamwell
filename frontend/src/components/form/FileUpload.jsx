import styled from "styled-components";
import Input from "./Input";

const FileInput = styled(Input)`
  height: auto;
  min-height: var(--layout-input-height);
  padding: var(--space-xs) var(--space-md) var(--space-xs) var(--space-xs);

  &::file-selector-button {
    margin-inline-end: var(--space-sm);
    padding: var(--space-xs) var(--space-sm);
    border: 1px solid var(--color-line);
    border-radius: var(--radius-sm);
    background: var(--color-bg);
    color: var(--color-text);
    font: inherit;
    font-weight: var(--font-weight-semibold);
    cursor: pointer;
  }

  &:hover:not(:disabled)::file-selector-button {
    background: var(--color-lavender);
  }

  &:disabled::file-selector-button {
    color: var(--color-text-subtle);
    cursor: not-allowed;
  }
`;

export default function FileUpload(props) {
  return <FileInput {...props} type="file" />;
}
