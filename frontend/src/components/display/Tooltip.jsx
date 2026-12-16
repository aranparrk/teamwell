import { cloneElement, useId, useState } from "react";
import styled from "styled-components";

const Wrapper = styled.span`
  position: relative;
  display: inline-flex;

  &[data-dismissed="true"] [role="tooltip"],
  &:not(:hover):not(:focus-within) [role="tooltip"] {
    display: none;
  }
`;

const Bubble = styled.span`
  position: absolute;
  z-index: 2;
  inset-block-end: 100%;
  inset-inline-start: 50%;
  transform: translateX(-50%);
  inline-size: max-content;
  max-inline-size: min(240px, 80vw);
  padding: var(--space-xs) var(--space-sm);
  border: 1px solid var(--color-line);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text);
  box-shadow: var(--shadow-card);
  font-size: var(--font-size-caption);
  line-height: var(--line-height-caption);

  &[data-align="start"] {
    inset-inline: 0 auto;
    transform: none;
  }

  &[data-align="end"] {
    inset-inline: auto 0;
    transform: none;
  }
`;

export default function Tooltip({ content, align = "center", children }) {
  const id = useId();
  const [dismissed, setDismissed] = useState(false);
  const description = [children.props["aria-describedby"], id]
    .filter(Boolean)
    .join(" ");

  return (
    <Wrapper
      data-dismissed={dismissed}
      onMouseEnter={() => setDismissed(false)}
      onFocus={() => setDismissed(false)}
      onKeyDown={(event) => {
        if (event.key === "Escape") setDismissed(true);
      }}
    >
      {cloneElement(children, { "aria-describedby": description })}
      <Bubble id={id} role="tooltip" data-align={align}>
        {content}
      </Bubble>
    </Wrapper>
  );
}
