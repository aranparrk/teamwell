import styled, { keyframes } from "styled-components";

const pulse = keyframes`
  50% {
    opacity: 0.55;
  }
`;

const Placeholder = styled.div`
  inline-size: ${({ $width }) => $width};
  block-size: ${({ $height }) => $height};
  border-radius: var(--radius-sm);
  background: var(--color-line);
  animation: ${pulse} 1.5s ease-in-out infinite;

  @media (prefers-reduced-motion: reduce) {
    animation: none;
  }
`;

export default function Skeleton({
  width = "100%",
  height = "var(--layout-input-height)",
  ...props
}) {
  return (
    <Placeholder
      {...props}
      $width={width}
      $height={height}
      aria-hidden="true"
    />
  );
}
