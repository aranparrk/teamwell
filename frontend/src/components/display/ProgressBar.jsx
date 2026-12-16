import styled from "styled-components";

const Track = styled.progress`
  appearance: none;
  display: block;
  inline-size: 100%;
  block-size: var(--space-sm);
  overflow: hidden;
  border: 0;
  border-radius: var(--radius-full);
  background: var(--color-lavender);
  color: var(--color-brand);

  &::-webkit-progress-bar {
    background: var(--color-lavender);
  }

  &::-webkit-progress-value {
    border-radius: var(--radius-full);
    background: var(--color-brand);
  }

  &::-moz-progress-bar {
    border-radius: var(--radius-full);
    background: var(--color-brand);
  }
`;

export default function ProgressBar({ label, ...props }) {
  return <Track aria-label={label} {...props} />;
}
